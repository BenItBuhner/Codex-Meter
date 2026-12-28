// MCP over Streamable HTTP (JSON responses). Tools read usage; refresh and resets depend on the grant's scopes.
import type { Account, Grant, Store } from './store.ts';
import type { Sync } from './sync.ts';
import { REFRESH_OFF_MESSAGE, RESETS_OFF_MESSAGE } from './scopes.ts';
import { json } from './util.ts';

const PROTOCOL = '2025-06-18';
const PROVIDER_NAMES: Record<string, string> = { claude: 'Claude', chatgpt: 'ChatGPT', grok: 'Grok', opencode: 'OpenCode', gemini: 'Gemini', copilot: 'GitHub Copilot' };

const accountArg = { type: 'object', properties: { account: { type: 'string', description: 'Account id from list_accounts, such as claude-1' } }, required: ['account'] };

const TOOLS = [
  { name: 'list_accounts', description: 'List every provider account synced to Codex Meter, with which device fetches it and how fresh its numbers are.', inputSchema: { type: 'object', properties: {} }, annotations: { readOnlyHint: true } },
  { name: 'get_usage', description: 'Current usage per limit window (percent used and reset time) for one account, or every account when none is given.', inputSchema: { type: 'object', properties: { account: { type: 'string' } } }, annotations: { readOnlyHint: true } },
  { name: 'refresh_usage', description: 'Ask the device that holds the account to fetch fresh usage now, then return it. At most once a minute per account.', inputSchema: accountArg, annotations: { readOnlyHint: false, idempotentHint: true } },
  { name: 'use_reset_credit', description: 'Spend one saved reset credit on the account. Off unless the account owner turned it on for this connection.', inputSchema: accountArg, annotations: { readOnlyHint: false, destructiveHint: true } },
];

export class Mcp {
  private store: Store;
  private sync: Sync;
  private now: () => number;
  private commandWaitMs: number;
  constructor(store: Store, sync: Sync, now: () => number, commandWaitMs = 20_000) { this.store = store; this.sync = sync; this.now = now; this.commandWaitMs = commandWaitMs; }

  async handle(req: Request, grant: Grant): Promise<Response> {
    const msg = (await req.json().catch(() => null)) as { jsonrpc?: string; id?: number | string; method?: string; params?: any } | null;
    if (!msg || msg.jsonrpc !== '2.0' || typeof msg.method !== 'string') return json({ jsonrpc: '2.0', id: null, error: { code: -32700, message: 'Parse error' } }, 400);
    if (msg.id === undefined) return new Response(null, { status: 202 }); // notification
    const reply = (result: unknown) => json({ jsonrpc: '2.0', id: msg.id, result });
    switch (msg.method) {
      case 'initialize':
        return reply({ protocolVersion: PROTOCOL, capabilities: { tools: { listChanged: false } }, serverInfo: { name: 'codex-meter', title: 'Codex Meter', version: '0.1.0' }, instructions: 'Read AI usage limits across the account owner\'s providers and accounts. Reset credits can only be used when the owner allowed it.' });
      case 'ping':
        return reply({});
      case 'tools/list':
        return reply({ tools: TOOLS });
      case 'tools/call':
        return reply(await this.call(grant, msg.params?.name, msg.params?.arguments ?? {}));
      default:
        return json({ jsonrpc: '2.0', id: msg.id, error: { code: -32601, message: `Unknown method ${msg.method}` } });
    }
  }

  /** Stable, label-free ids: claude-1, claude-2, chatgpt-1 ... */
  private async named(userId: string) {
    const list = (await this.store.accounts(userId)).sort((a, b) => a.provider.localeCompare(b.provider) || a.ref.localeCompare(b.ref));
    const counts: Record<string, number> = {};
    return list.map((a) => {
      const n = (counts[a.provider] = (counts[a.provider] ?? 0) + 1);
      return { id: `${a.provider}-${n}`, name: `${PROVIDER_NAMES[a.provider] ?? a.provider} (account ${n})`, account: a };
    });
  }

  private async usage(a: Account) {
    const s = await this.store.latest(a.id);
    const age = s ? Math.round((this.now() - s.takenAt) / 60_000) : null;
    return {
      updated: s ? new Date(s.takenAt).toISOString() : null,
      minutesAgo: age,
      limits: (s?.summary?.windows ?? []).map((w) => ({ window: w.name, usedPercent: Math.round(w.usedPercent * 10) / 10, leftPercent: Math.round((100 - w.usedPercent) * 10) / 10, resetsAt: w.resetsAt ? new Date(w.resetsAt).toISOString() : null })),
      resetCredits: s?.summary?.resetCredits ?? null,
    };
  }

  private async call(grant: Grant, name: string, args: Record<string, unknown>) {
    const text = (v: unknown, isError = false) => ({ content: [{ type: 'text', text: typeof v === 'string' ? v : JSON.stringify(v, null, 2) }], ...(v && typeof v === 'object' && !isError ? { structuredContent: v } : {}), isError });
    const accounts = await this.named(grant.userId);
    const find = (id: unknown) => accounts.find((x) => x.id === id);
    const devices = new Map((await this.store.devices(grant.userId)).map((d) => [d.id, d]));
    grant.lastUsed = this.now();
    if (!await this.store.touchGrant(grant)) return text('This connection has been revoked.', true);

    if (name === 'list_accounts') {
      const out = [];
      for (const x of accounts) {
        const s = await this.store.latest(x.account.id);
        const d = x.account.fetcherDeviceId ? devices.get(x.account.fetcherDeviceId) : undefined;
        out.push({ id: x.id, name: x.name, provider: x.account.provider, fetchedBy: d?.platform ?? null, updated: s ? new Date(s.takenAt).toISOString() : null });
      }
      return text({ accounts: out });
    }
    if (name === 'get_usage') {
      const pick = args.account ? [find(args.account)] : accounts;
      if (pick.some((x) => !x)) return text(`No account named ${String(args.account)}. Call list_accounts for the ids.`, true);
      const out = [];
      for (const x of pick) out.push({ id: x!.id, name: x!.name, ...(await this.usage(x!.account)) });
      return text({ accounts: out });
    }
    if (name === 'refresh_usage' || name === 'use_reset_credit') {
      const reset = name === 'use_reset_credit';
      if (!grant.scopes.includes(reset ? 'resets:use' : 'usage:refresh')) return text(reset ? RESETS_OFF_MESSAGE : REFRESH_OFF_MESSAGE, true);
      const x = find(args.account);
      if (!x) return text(`No account named ${String(args.account)}. Call list_accounts for the ids.`, true);
      if (!reset) {
        const key = `rl:refresh:${x.account.id}`;
        if (await this.store.getKv(key, this.now())) return text({ note: 'Refreshed less than a minute ago; here are those numbers.', id: x.id, name: x.name, ...(await this.usage(x.account)) });
        await this.store.putKv(key, '1', this.now() + 60_000);
      }
      const c = await this.sync.request(grant.userId, x.account.ref, reset ? 'use_reset' : 'refresh', `mcp:${grant.id}`);
      const done = c && c.state === 'pending' ? await this.sync.await(c.id, this.commandWaitMs) : c;
      const fresh = (await this.store.accounts(grant.userId)).find((a) => a.id === x.account.id)!;
      if (!done || done.state !== 'done') {
        const why = done?.result === 'no_device' ? 'No device that holds this account is online.' : done?.state === 'failed' ? `The device could not do it: ${done.result ?? 'unknown error'}.` : 'The device did not answer in time.';
        return text(`${why} Last known usage: ${JSON.stringify(await this.usage(fresh))}`, true);
      }
      return text({ id: x.id, name: x.name, ...(reset ? { resetUsed: true } : {}), ...(await this.usage(fresh)) });
    }
    return text(`Unknown tool ${name}.`, true);
  }
}
