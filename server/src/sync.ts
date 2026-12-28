// Fetcher election, snapshots, history and relayed commands.
import type { Account, Command, CommandKind, Device, Holding, MeterSummary, Platform, Store } from './store.ts';
import { randomToken } from './util.ts';

export const DEFAULT_CADENCE_MS = 5 * 60_000;
export const HISTORY_BUCKET_MS = 5 * 60_000;
export const COMMAND_TTL_MS = 2 * 60_000;
export const DEVICE_ONLINE_MS = 2 * 60_000;

// Always-on platforms win ties: desktops rarely sleep, iOS background time is scarce.
const PLATFORM_RANK: Record<Platform, number> = { windows: 0, linux: 0, macos: 1, android: 2, ios: 3 };

/** Wakes long-polls in this instance; other instances fall back to polling the store. */
export class Signal {
  private waiters = new Set<() => void>();
  notify() { for (const w of this.waiters) w(); this.waiters.clear(); }
  wait(ms: number): Promise<void> {
    return new Promise((resolve) => {
      const done = () => { clearTimeout(t); this.waiters.delete(done); resolve(); };
      const t = setTimeout(done, ms);
      this.waiters.add(done);
    });
  }
}

export interface HeldAccount {
  ref: string;
  provider: string;
  labelSealed?: string;
  healthy: boolean; // false when the device is signed out or its last fetch failed
  cadenceMs?: number;
}

export class Sync {
  private store: Store;
  private now: () => number;
  readonly signal: Signal;
  constructor(store: Store, now: () => number, signal = new Signal()) { this.store = store; this.now = now; this.signal = signal; }

  /** Whether the current fetcher has lost the lease. */
  private async stale(a: Account): Promise<boolean> {
    if (!a.fetcherDeviceId) return true;
    const holding = (await this.store.holdings(a.id)).find((h) => h.deviceId === a.fetcherDeviceId);
    if (!holding || !holding.healthy) return true;
    const since = Math.max(a.lastUpload, a.fetcherSince);
    return this.now() - since > 2 * (holding.cadenceMs || DEFAULT_CADENCE_MS);
  }

  /** Best healthy, recently seen holder other than the stale fetcher. */
  private async pickHolder(a: Account, devices: Device[]): Promise<string | null> {
    const byId = new Map(devices.map((d) => [d.id, d]));
    const now = this.now();
    const candidates = (await this.store.holdings(a.id))
      .filter((h) => h.healthy && h.deviceId !== a.fetcherDeviceId)
      .map((h) => ({ h, d: byId.get(h.deviceId) }))
      .filter((x): x is { h: Holding; d: Device } => !!x.d && now - x.d.lastSeen < DEVICE_ONLINE_MS);
    candidates.sort((p, q) => PLATFORM_RANK[p.d.platform] - PLATFORM_RANK[q.d.platform] || q.h.lastOk - p.h.lastOk);
    return candidates[0]?.d.id ?? null;
  }

  /** A device reports which accounts it holds; returns the state it should show and act on. */
  async checkIn(device: Device, held: HeldAccount[] | undefined) {
    const now = this.now();
    device.lastSeen = now;
    if (!await this.store.touchDevice(device)) return null;
    if (held) {
      for (const x of held) {
        let a = await this.store.accountByRef(device.userId, x.ref);
        if (!a) {
          a = { id: randomToken(12), userId: device.userId, provider: x.provider, ref: x.ref, labelSealed: x.labelSealed ?? '', fetcherDeviceId: null, fetcherSince: 0, lastUpload: 0 };
          a = await this.store.putAccount(a);
        } else if (x.labelSealed && x.labelSealed !== a.labelSealed) {
          a.labelSealed = x.labelSealed;
          a = await this.store.putAccount(a);
        }
        const prev = (await this.store.holdings(a.id)).find((h) => h.deviceId === device.id);
        await this.store.putHolding({ accountId: a.id, deviceId: device.id, healthy: x.healthy, lastOk: x.healthy ? now : prev?.lastOk ?? 0, cadenceMs: x.cadenceMs ?? DEFAULT_CADENCE_MS });
      }
      // Accounts this device no longer reports are marked unhealthy here, so a takeover can happen.
      const refs = new Set(held.map((x) => x.ref));
      for (const a of await this.store.accounts(device.userId)) {
        if (refs.has(a.ref)) continue;
        const h = (await this.store.holdings(a.id)).find((y) => y.deviceId === device.id);
        if (h && h.healthy) await this.store.putHolding({ ...h, healthy: false });
      }
    }
    return this.state(device);
  }

  async state(device: Device) {
    const devices = await this.store.devices(device.userId);
    const accounts = await this.store.accounts(device.userId);
    const out = [];
    for (const a of accounts) {
      await this.elect(a, devices);
      const fresh = (await this.store.accountByRef(device.userId, a.ref))!;
      const snap = await this.store.latest(a.id);
      const holds = (await this.store.holdings(a.id)).some((h) => h.deviceId === device.id && h.healthy);
      out.push({
        ref: a.ref,
        provider: a.provider,
        labelSealed: fresh.labelSealed,
        fetcher: fresh.fetcherDeviceId,
        youAreFetcher: fresh.fetcherDeviceId === device.id,
        youHold: holds,
        snapshot: snap && { takenAt: snap.takenAt, by: snap.deviceId, bodySealed: snap.bodySealed },
      });
    }
    const commands = await this.pendingFor(device.id);
    return {
      now: this.now(),
      accounts: out,
      devices: devices.map((d) => ({ id: d.id, platform: d.platform, nameSealed: d.nameSealed, online: this.now() - d.lastSeen < DEVICE_ONLINE_MS })),
      commands,
    };
  }

  private async elect(a: Account, devices: Device[]) {
    if (!(await this.stale(a))) return;
    const next = await this.pickHolder(a, devices);
    if (next) await this.store.casFetcher(a.id, a.fetcherDeviceId, next, this.now());
  }

  /** Upload from a device. Only the fetcher's upload becomes the snapshot; others may take over a stale lease. */
  async upload(device: Device, ref: string, takenAt: number, bodySealed: string, summary: MeterSummary | null) {
    const a = await this.store.accountByRef(device.userId, ref);
    if (!a) return { ok: false as const, status: 404, code: 'unknown_account' };
    const holds = (await this.store.holdings(a.id)).some((h) => h.deviceId === device.id && h.healthy);
    if (!holds) return { ok: false as const, status: 409, code: 'not_holding', fetcher: a.fetcherDeviceId };
    if (a.fetcherDeviceId !== device.id) {
      if (!(await this.stale(a))) return { ok: false as const, status: 409, code: 'not_fetcher', fetcher: a.fetcherDeviceId };
      if (!(await this.store.casFetcher(a.id, a.fetcherDeviceId, device.id, this.now()))) {
        return { ok: false as const, status: 409, code: 'not_fetcher', fetcher: (await this.store.accountByRef(device.userId, ref))?.fetcherDeviceId };
      }
    }
    const t = Math.min(takenAt, this.now());
    const saved = await this.store.putSnapshot({ accountId: a.id, takenAt: t, deviceId: device.id, bodySealed, summary: sanitizeSummary(summary) });
    if (!saved) return { ok: false as const, status: 409, code: 'not_fetcher' };
    await this.store.putHistory(a.id, bucketOf(t), bodySealed);
    const h = (await this.store.holdings(a.id)).find((x) => x.deviceId === device.id);
    if (h) await this.store.putHolding({ ...h, healthy: true, lastOk: this.now() });
    this.signal.notify();
    return { ok: true as const };
  }

  /** Gap fill: any holder may add history points for buckets the server lacks. */
  async backfill(device: Device, ref: string, points: { at: number; bodySealed: string }[]) {
    const a = await this.store.accountByRef(device.userId, ref);
    if (!a) return null;
    let added = 0;
    for (const p of points.slice(0, 2000)) {
      if (p.at > this.now()) continue;
      if (await this.store.putHistory(a.id, bucketOf(p.at), p.bodySealed)) added++;
    }
    return added;
  }

  async request(userId: string, ref: string, kind: CommandKind, origin: string): Promise<Command | null> {
    const a = await this.store.accountByRef(userId, ref);
    if (!a) return null;
    await this.elect(a, await this.store.devices(userId));
    const fresh = (await this.store.accountByRef(userId, ref))!;
    // A fetcher that lost the account (or went quiet) with nobody to take over cannot answer.
    const target = fresh.fetcherDeviceId && !(await this.stale(fresh)) ? fresh.fetcherDeviceId : null;
    const now = this.now();
    const c: Command = { id: randomToken(12), userId, accountId: a.id, kind, origin, state: target ? 'pending' : 'failed', targetDeviceId: target, created: now, expires: now + COMMAND_TTL_MS, result: target ? undefined : 'no_device' };
    await this.store.putCommand(c);
    this.signal.notify();
    return c;
  }

  async pendingFor(deviceId: string) {
    const now = this.now();
    const out = [];
    for (const c of await this.store.commandsFor(deviceId)) {
      if (c.state !== 'pending' && c.state !== 'delivered') continue;
      if (c.expires < now) { await this.store.putCommand({ ...c, state: 'expired' }); continue; }
      if (c.state === 'pending') await this.store.putCommand({ ...c, state: 'delivered' });
      const a = (await this.store.accounts(c.userId)).find((x) => x.id === c.accountId);
      out.push({ id: c.id, kind: c.kind, ref: a?.ref, origin: c.origin.split(':')[0] });
    }
    return out;
  }

  async complete(device: Device, id: string, ok: boolean, result?: string) {
    const c = await this.store.command(id);
    if (!c || c.targetDeviceId !== device.id) return false;
    await this.store.putCommand({ ...c, state: ok ? 'done' : 'failed', result: result?.slice(0, 200) });
    this.signal.notify();
    return true;
  }

  /** Waits for a command to finish, using the signal and a store poll for multi-instance hosts. */
  async await(id: string, timeoutMs: number): Promise<Command | null> {
    const end = this.now() + timeoutMs;
    for (;;) {
      const c = await this.store.command(id);
      if (!c || c.state === 'done' || c.state === 'failed' || c.state === 'expired') return c;
      const left = end - this.now();
      if (left <= 0) return c;
      await this.signal.wait(Math.min(left, 500));
    }
  }
}

export function bucketOf(t: number) { return Math.floor(t / HISTORY_BUCKET_MS) * HISTORY_BUCKET_MS; }

/** Keeps only numbers and short window names; anything else a client sends is dropped. */
export function sanitizeSummary(s: MeterSummary | null | undefined): MeterSummary | null {
  if (!s || !Array.isArray(s.windows)) return null;
  const windows = s.windows.slice(0, 8).map((w) => ({
    name: String(w.name ?? '').replace(/[^A-Za-z0-9 -]/g, '').slice(0, 24),
    usedPercent: Math.max(0, Math.min(100, Number(w.usedPercent) || 0)),
    resetsAt: typeof w.resetsAt === 'number' ? w.resetsAt : null,
  }));
  const rc = s.resetCredits;
  return { windows, resetCredits: typeof rc === 'number' && rc >= 0 && rc < 1000 ? Math.floor(rc) : null };
}
