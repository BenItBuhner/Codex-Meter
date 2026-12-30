import { createApp } from '../src/app.ts';
import { MemoryStore, type Store } from '../src/store.ts';
import { DevVerifier } from '../src/identity.ts';
import { b64url, sha256 } from '../src/util.ts';

export function setup(store: Store = new MemoryStore()) {
  let offset = 0;
  const now = () => Date.now() + offset;
  const app = createApp({ store, verifier: new DevVerifier(), secret: 'test-secret', devAuth: true, now, longPollMs: 2000, commandWaitMs: 3000 });
  const call = async (method: string, path: string, token?: string, body?: unknown, form?: Record<string, string>) => {
    const headers: Record<string, string> = {};
    if (token) headers.authorization = `Bearer ${token}`;
    let payload: BodyInit | undefined;
    if (form) { headers.origin = 'https://sync.test'; payload = new URLSearchParams(form); }
    else if (body !== undefined) { headers['content-type'] = 'application/json'; payload = JSON.stringify(body); }
    const res = await app.fetch(new Request(`https://sync.test${path}`, { method, headers, body: payload, redirect: 'manual' }));
    const text = await res.text();
    let data: any = null;
    try { data = JSON.parse(text); } catch { data = text; }
    return { status: res.status, data, headers: res.headers };
  };
  const device = async (user: string, platform: string) => {
    const r = await call('POST', '/v1/devices', `dev:${user}`, { platform, nameSealed: 'sealed-name' });
    return r.data as { deviceId: string; token: string };
  };
  return { app, call, device, advance: (ms: number) => { offset += ms; }, now };
}

export const summary = (used: number) => ({ windows: [{ name: '5-hour', usedPercent: used, resetsAt: Date.now() + 3600_000 }, { name: 'Weekly', usedPercent: used / 2, resetsAt: null }], resetCredits: 2 });

/** Runs the OAuth consent flow with PKCE and returns an MCP access token. */
export async function connectAgent(t: ReturnType<typeof setup>, user: string, allow: Record<string, boolean> = {}) {
  const reg = await t.call('POST', '/oauth/register', undefined, { client_name: 'Test agent', redirect_uris: ['http://localhost:9999/cb'] });
  const verifier = b64url(crypto.getRandomValues(new Uint8Array(32)));
  const challenge = await sha256(verifier);
  const q = new URLSearchParams({ response_type: 'code', client_id: reg.data.client_id, redirect_uri: 'http://localhost:9999/cb', code_challenge: challenge, code_challenge_method: 'S256', state: 'xyz', scope: 'usage:read usage:refresh resets:use' });
  const page = await t.call('GET', `/oauth/authorize?${q}`);
  const form: Record<string, string> = { client_id: reg.data.client_id, redirect_uri: 'http://localhost:9999/cb', state: 'xyz', code_challenge: challenge, session: `dev:${user}`, decision: 'allow' };
  // Mirror the consent page's default switches unless the test overrides them.
  const defaults: Record<string, boolean> = { 'usage:refresh': /name="scope_usage:refresh" checked/.test(page.data), 'resets:use': /name="scope_resets:use" checked/.test(page.data) };
  for (const [k, v] of Object.entries({ ...defaults, ...allow })) if (v) form[`scope_${k}`] = 'on';
  const sub = await t.call('POST', '/oauth/authorize', undefined, undefined, form);
  const code = new URL(sub.headers.get('location')!).searchParams.get('code')!;
  const tok = await t.call('POST', '/oauth/token', undefined, undefined, { grant_type: 'authorization_code', code, code_verifier: verifier, client_id: reg.data.client_id, redirect_uri: 'http://localhost:9999/cb' });
  return { token: tok.data.access_token as string, scope: tok.data.scope as string, page: page.data as string };
}

export async function mcpCall(t: ReturnType<typeof setup>, token: string, name: string, args: Record<string, unknown> = {}) {
  const r = await t.call('POST', '/mcp', token, { jsonrpc: '2.0', id: 1, method: 'tools/call', params: { name, arguments: args } });
  return r.data.result as { content: { text: string }[]; isError: boolean; structuredContent?: any };
}
