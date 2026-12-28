// Storage behind one small interface. MemoryStore serves tests and the local demo;
// The hosted Worker uses D1Store.

export type Platform = 'android' | 'ios' | 'macos' | 'windows' | 'linux';

export interface Device {
  id: string;
  userId: string;
  platform: Platform;
  nameSealed: string; // E2E-sealed by the client; opaque here
  tokenHash: string;
  lastSeen: number;
  created: number;
}

export interface Account {
  id: string;
  userId: string;
  provider: string; // coarse kind: claude, chatgpt, grok, ...
  ref: string; // HMAC of the account key under the user's sync key; never an email
  labelSealed: string;
  fetcherDeviceId: string | null;
  fetcherSince: number;
  lastUpload: number;
}

export interface Holding {
  accountId: string;
  deviceId: string;
  healthy: boolean;
  lastOk: number;
  cadenceMs: number;
}

/** Plain numbers the MCP server may read without a device online. */
export interface MeterSummary {
  windows: { name: string; usedPercent: number; resetsAt: number | null }[];
  resetCredits?: number | null;
}

export interface Snapshot {
  accountId: string;
  takenAt: number;
  deviceId: string;
  bodySealed: string;
  summary: MeterSummary | null;
}

export type CommandKind = 'refresh' | 'use_reset';
export type CommandState = 'pending' | 'delivered' | 'done' | 'failed' | 'expired';

export interface Command {
  id: string;
  userId: string;
  accountId: string;
  kind: CommandKind;
  origin: string; // device:<id> or mcp:<clientId>
  state: CommandState;
  targetDeviceId: string | null;
  created: number;
  expires: number;
  result?: string;
}

export interface Grant {
  id: string;
  userId: string;
  clientId: string;
  clientName: string;
  scopes: string[];
  tokenHash: string;
  created: number;
  lastUsed: number;
}

export interface Store {
  putDevice(d: Device): Promise<void>;
  touchDevice(d: Device): Promise<boolean>;
  deviceByTokenHash(h: string): Promise<Device | null>;
  devices(userId: string): Promise<Device[]>;
  deleteDevice(userId: string, id: string): Promise<boolean>;

  accountByRef(userId: string, ref: string): Promise<Account | null>;
  accounts(userId: string): Promise<Account[]>;
  putAccount(a: Account): Promise<Account>;
  /** Compare-and-set the fetcher lease; returns false when someone else won. */
  casFetcher(accountId: string, expected: string | null, next: string | null, now: number): Promise<boolean>;

  putHolding(h: Holding): Promise<void>;
  holdings(accountId: string): Promise<Holding[]>;
  deleteHoldingsFor(deviceId: string): Promise<void>;

  putSnapshot(s: Snapshot): Promise<boolean>;
  latest(accountId: string): Promise<Snapshot | null>;
  /** History points bucketed by time (5 min); first write per bucket wins. */
  putHistory(accountId: string, bucket: number, bodySealed: string): Promise<boolean>;
  history(accountId: string, from: number, to: number): Promise<{ bucket: number; bodySealed: string }[]>;

  putCommand(c: Command): Promise<void>;
  command(id: string): Promise<Command | null>;
  commandsFor(deviceId: string): Promise<Command[]>;

  putGrant(g: Grant): Promise<void>;
  touchGrant(g: Grant): Promise<boolean>;
  setGrantScopes(g: Grant): Promise<boolean>;
  grantByTokenHash(h: string): Promise<Grant | null>;
  grants(userId: string): Promise<Grant[]>;
  deleteGrant(userId: string, id: string): Promise<boolean>;

  putKv(key: string, value: string, expires: number): Promise<void>;
  getKv(key: string, now: number): Promise<string | null>;
  takeKv(key: string, now: number): Promise<string | null>;
}

export class MemoryStore implements Store {
  private d = new Map<string, Device>();
  private a = new Map<string, Account>();
  private h = new Map<string, Holding>();
  private s = new Map<string, Snapshot>();
  private hist = new Map<string, Map<number, string>>();
  private c = new Map<string, Command>();
  private g = new Map<string, Grant>();
  private kv = new Map<string, { value: string; expires: number }>();

  async putDevice(x: Device) { this.d.set(x.id, { ...x }); }
  async touchDevice(d: Device) {
    const stored = this.d.get(d.id);
    if (!stored || stored.userId !== d.userId) return false;
    stored.lastSeen = d.lastSeen;
    return true;
  }
  async deviceByTokenHash(t: string) { for (const x of this.d.values()) if (x.tokenHash === t) return { ...x }; return null; }
  async devices(u: string) { return [...this.d.values()].filter((x) => x.userId === u).map((x) => ({ ...x })); }
  async deleteDevice(u: string, id: string) {
    const x = this.d.get(id);
    if (!x || x.userId !== u) return false;
    this.d.delete(id);
    await this.deleteHoldingsFor(id);
    return true;
  }

  async accountByRef(u: string, ref: string) { for (const x of this.a.values()) if (x.userId === u && x.ref === ref) return { ...x }; return null; }
  async accounts(u: string) { return [...this.a.values()].filter((x) => x.userId === u).map((x) => ({ ...x })); }
  async putAccount(x: Account) {
    const current = [...this.a.values()].find(a => a.userId === x.userId && a.ref === x.ref);
    if (current && x.labelSealed) current.labelSealed = x.labelSealed;
    if (!current) this.a.set(x.id, { ...x });
    return { ...(current ?? x) };
  }
  async casFetcher(id: string, expected: string | null, next: string | null, now: number) {
    const x = this.a.get(id);
    if (!x || x.fetcherDeviceId !== expected) return false;
    x.fetcherDeviceId = next;
    x.fetcherSince = now;
    x.lastUpload = now;
    return true;
  }

  async putHolding(x: Holding) { this.h.set(`${x.accountId}/${x.deviceId}`, { ...x }); }
  async holdings(id: string) { return [...this.h.values()].filter((x) => x.accountId === id).map((x) => ({ ...x })); }
  async deleteHoldingsFor(dev: string) { for (const [k, x] of this.h) if (x.deviceId === dev) this.h.delete(k); }

  async putSnapshot(x: Snapshot) {
    const acct = this.a.get(x.accountId);
    if (acct?.fetcherDeviceId !== x.deviceId || !this.h.get(`${x.accountId}/${x.deviceId}`)?.healthy) return false;
    this.s.set(x.accountId, { ...x });
    acct.lastUpload = x.takenAt;
    return true;
  }
  async latest(id: string) { const x = this.s.get(id); return x ? { ...x } : null; }
  async putHistory(id: string, bucket: number, body: string) {
    let m = this.hist.get(id);
    if (!m) this.hist.set(id, (m = new Map()));
    if (m.has(bucket)) return false;
    m.set(bucket, body);
    return true;
  }
  async history(id: string, from: number, to: number) {
    const m = this.hist.get(id) ?? new Map<number, string>();
    return [...m].filter(([b]) => b >= from && b <= to).sort((p, q) => p[0] - q[0]).map(([bucket, bodySealed]) => ({ bucket, bodySealed }));
  }

  async putCommand(x: Command) { this.c.set(x.id, { ...x }); }
  async command(id: string) { const x = this.c.get(id); return x ? { ...x } : null; }
  async commandsFor(dev: string) { return [...this.c.values()].filter((x) => x.targetDeviceId === dev).map((x) => ({ ...x })); }

  async putGrant(x: Grant) { this.g.set(x.id, { ...x, scopes: [...x.scopes] }); }
  async touchGrant(g: Grant) {
    const stored = this.g.get(g.id);
    if (!stored || stored.userId !== g.userId) return false;
    stored.lastUsed = g.lastUsed;
    return true;
  }
  async setGrantScopes(g: Grant) {
    const stored = this.g.get(g.id);
    if (!stored || stored.userId !== g.userId) return false;
    stored.scopes = [...g.scopes];
    return true;
  }
  async grantByTokenHash(t: string) { for (const x of this.g.values()) if (x.tokenHash === t) return { ...x, scopes: [...x.scopes] }; return null; }
  async grants(u: string) { return [...this.g.values()].filter((x) => x.userId === u).map((x) => ({ ...x, scopes: [...x.scopes] })); }
  async deleteGrant(u: string, id: string) { const x = this.g.get(id); if (!x || x.userId !== u) return false; this.g.delete(id); return true; }

  async putKv(k: string, v: string, expires: number) { this.kv.set(k, { value: v, expires }); }
  async getKv(k: string, now: number) { const x = this.kv.get(k); return x && x.expires > now ? x.value : null; }
  async takeKv(k: string, now: number) { const x = this.kv.get(k); this.kv.delete(k); return x && x.expires > now ? x.value : null; }
}
