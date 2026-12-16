import { test } from 'node:test';
import assert from 'node:assert/strict';
import { setup, summary, connectAgent, mcpCall } from './helpers.ts';
import { RESETS_OFF_MESSAGE } from '../src/scopes.ts';

async function withAccount() {
  const t = setup();
  const pc = await t.device('user_a', 'windows');
  await t.call('POST', '/v1/state', pc.token, { held: [{ ref: 'acctA', provider: 'claude', healthy: true }, { ref: 'acctB', provider: 'chatgpt', healthy: true }] });
  await t.call('PUT', '/v1/accounts/acctA/snapshot', pc.token, { bodySealed: 'x', summary: summary(42) });
  return { t, pc };
}

/** A device that answers relayed commands, like the apps do. */
function answerer(t: ReturnType<typeof setup>, token: string, used: number) {
  return (async () => {
    const live = await t.call('GET', '/v1/live?wait=2', token);
    for (const c of live.data.commands) {
      await t.call('PUT', `/v1/accounts/${c.ref}/snapshot`, token, { bodySealed: 'y', summary: { ...summary(used), resetCredits: c.kind === 'use_reset' ? 1 : 2 } });
      await t.call('POST', `/v1/commands/${c.id}/result`, token, { ok: true });
    }
  })();
}

test('MCP without a token points the client at OAuth', async () => {
  const t = setup();
  const r = await t.call('POST', '/mcp', undefined, { jsonrpc: '2.0', id: 1, method: 'initialize' });
  assert.equal(r.status, 401);
  assert.match(r.headers.get('www-authenticate')!, /resource_metadata="https:\/\/sync\.test\/\.well-known\/oauth-protected-resource"/);
  const meta = await t.call('GET', '/.well-known/oauth-authorization-server');
  assert.deepEqual(meta.data.code_challenge_methods_supported, ['S256']);
});

test('consent starts with refresh on and resets off, even when the client asks for resets', async () => {
  const { t } = await withAccount();
  const a = await connectAgent(t, 'user_a');
  assert.equal(a.scope, 'usage:read usage:refresh');
  assert.match(a.page, /name="scope_resets:use"  >/);
});

test('agents read usage for every account without labels or emails', async () => {
  const { t } = await withAccount();
  const { token } = await connectAgent(t, 'user_a');
  const init = await t.call('POST', '/mcp', token, { jsonrpc: '2.0', id: 1, method: 'initialize', params: {} });
  assert.equal(init.data.result.serverInfo.name, 'codex-meter');
  const tools = await t.call('POST', '/mcp', token, { jsonrpc: '2.0', id: 2, method: 'tools/list' });
  assert.deepEqual(tools.data.result.tools.map((x: any) => x.name), ['list_accounts', 'get_usage', 'refresh_usage', 'use_reset_credit']);
  const list = await mcpCall(t, token, 'list_accounts');
  assert.deepEqual(list.structuredContent.accounts.map((x: any) => x.name), ['ChatGPT (account 1)', 'Claude (account 1)']);
  const u = await mcpCall(t, token, 'get_usage', { account: 'claude-1' });
  assert.equal(u.structuredContent.accounts[0].limits[0].usedPercent, 42);
  assert.equal(u.structuredContent.accounts[0].limits[0].leftPercent, 58);
  assert.doesNotMatch(JSON.stringify(u), /acctA|sealed/);
});

test('reset is listed but blocked with a clear message until the owner allows it', async () => {
  const { t, pc } = await withAccount();
  const { token } = await connectAgent(t, 'user_a');
  const r = await mcpCall(t, token, 'use_reset_credit', { account: 'claude-1' });
  assert.equal(r.isError, true);
  assert.equal(r.content[0].text, RESETS_OFF_MESSAGE);
  // The owner turns it on later in Settings, Connected agents.
  const agents = await t.call('GET', '/v1/agents', pc.token);
  assert.deepEqual(agents.data.agents[0].scopes, ['usage:read', 'usage:refresh']);
  await t.call('PATCH', `/v1/agents/${agents.data.agents[0].id}`, pc.token, { scopes: ['usage:refresh', 'resets:use'] });
  const answering = answerer(t, pc.token, 0);
  const ok = await mcpCall(t, token, 'use_reset_credit', { account: 'claude-1' });
  await answering;
  assert.equal(ok.isError, false);
  assert.equal(ok.structuredContent.resetUsed, true);
  assert.equal(ok.structuredContent.resetCredits, 1);
});

test('refresh goes to the holding device, then is rate limited', async () => {
  const { t, pc } = await withAccount();
  const { token } = await connectAgent(t, 'user_a');
  const answering = answerer(t, pc.token, 55);
  const r = await mcpCall(t, token, 'refresh_usage', { account: 'claude-1' });
  await answering;
  assert.equal(r.isError, false);
  assert.equal(r.structuredContent.limits[0].usedPercent, 55);
  const again = await mcpCall(t, token, 'refresh_usage', { account: 'claude-1' });
  assert.match(again.structuredContent.note, /less than a minute ago/);
});

test('refresh says plainly when no device holds the account', async () => {
  const { t, pc } = await withAccount();
  const { token } = await connectAgent(t, 'user_a');
  await t.call('POST', '/v1/state', pc.token, { held: [] });
  const r = await mcpCall(t, token, 'refresh_usage', { account: 'claude-1' });
  assert.equal(r.isError, true);
  assert.match(r.content[0].text, /No device that holds this account is online/);
});

test('refresh can be switched off per agent, and a disconnected agent is locked out', async () => {
  const { t, pc } = await withAccount();
  const { token } = await connectAgent(t, 'user_a', { 'usage:refresh': false });
  const r = await mcpCall(t, token, 'refresh_usage', { account: 'claude-1' });
  assert.match(r.content[0].text, /Refreshing usage is turned off/);
  const id = (await t.call('GET', '/v1/agents', pc.token)).data.agents[0].id;
  await t.call('DELETE', `/v1/agents/${id}`, pc.token);
  assert.equal((await t.call('POST', '/mcp', token, { jsonrpc: '2.0', id: 1, method: 'ping' })).status, 401);
});

test('OAuth refuses a wrong PKCE verifier and unknown redirects', async () => {
  const t = setup();
  const bad = await t.call('POST', '/oauth/register', undefined, { redirect_uris: ['http://evil.example/cb'] });
  assert.equal(bad.status, 400);
  const reg = await t.call('POST', '/oauth/register', undefined, { redirect_uris: ['http://localhost:1/cb'] });
  const page = await t.call('GET', `/oauth/authorize?response_type=code&client_id=${encodeURIComponent(reg.data.client_id)}&redirect_uri=${encodeURIComponent('http://localhost:2/cb')}&code_challenge=x&code_challenge_method=S256`);
  assert.equal(page.status, 400);
  const sub = await t.call('POST', '/oauth/authorize', undefined, undefined, { client_id: reg.data.client_id, redirect_uri: 'http://localhost:1/cb', code_challenge: 'abc', session: 'dev:user_a', decision: 'allow' });
  const code = new URL(sub.headers.get('location')!).searchParams.get('code')!;
  const tok = await t.call('POST', '/oauth/token', undefined, undefined, { grant_type: 'authorization_code', code, code_verifier: 'wrong', client_id: reg.data.client_id, redirect_uri: 'http://localhost:1/cb' });
  assert.equal(tok.data.error, 'invalid_grant');
});
