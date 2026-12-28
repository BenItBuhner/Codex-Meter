import { test } from 'node:test';
import assert from 'node:assert/strict';
import { DatabaseSync } from 'node:sqlite';
import { readFileSync } from 'node:fs';
import { D1Store, type Database } from '../src/d1.ts';
import worker from '../src/workers.ts';
import { setup, summary, connectAgent, mcpCall } from './helpers.ts';

// Exercise the real migration and statements, including D1's transactional batch semantics.
function database(): Database {
  const sql = new DatabaseSync(':memory:');
  sql.exec(readFileSync(new URL('../migrations/0001_connect.sql', import.meta.url), 'utf8'));
  return {
    prepare(query) {
      const stmt = sql.prepare(query);
      let values: (string | number | null)[] = [];
      return {
        bind(...v) { values = v; return this; },
        async all<T>() { return { results: stmt.all(...values).map(row => ({ ...row })) as T[] }; },
        async run() { return { meta: { changes: Number(stmt.run(...values).changes) } }; },
      };
    },
    async batch(statements) {
      sql.exec('BEGIN');
      try {
        const results = [];
        for (const stmt of statements) results.push(await stmt.run());
        sql.exec('COMMIT');
        return results;
      } catch (error) {
        sql.exec('ROLLBACK');
        throw error;
      }
    },
  };
}

test('a device upload survives a new handler and only its owner can read it over MCP', async () => {
  const db = database();
  const first = setup(new D1Store(db));
  const device = await first.device('user_a', 'android');
  const state = await first.call('POST', '/v1/state', device.token, {
    held: [{ ref: 'acctA', provider: 'claude', healthy: true }],
  });
  assert.equal(state.data.accounts[0].youAreFetcher, true);
  const upload = await first.call('PUT', '/v1/accounts/acctA/snapshot', device.token, {
    bodySealed: 'opaque', summary: summary(43),
  });
  assert.equal(upload.status, 200);
  const agent = await connectAgent(first, 'user_a');
  const second = setup(new D1Store(db));
  const result = await mcpCall(second, agent.token, 'get_usage');
  assert.equal(result.structuredContent.accounts[0].limits[0].usedPercent, 43);
  assert.ok(!JSON.stringify(result).includes('opaque'));
  const stranger = await connectAgent(second, 'user_b');
  assert.deepEqual((await mcpCall(second, stranger.token, 'list_accounts')).structuredContent.accounts, []);
  const agents = await second.call('GET', '/v1/agents', device.token);
  const path = '/v1/agents/' + agents.data.agents[0].id;
  assert.equal((await second.call('DELETE', path, device.token)).status, 204);
  assert.equal((await first.call('POST', '/mcp', agent.token, {})).status, 401);
});

test('single-use codes, history and leases are shared across instances', async () => {
  const db = database();
  const a = new D1Store(db);
  const b = new D1Store(db);
  await a.putKv('code', 'once', 100);
  assert.deepEqual(await Promise.all([a.takeKv('code', 50), b.takeKv('code', 50)]), ['once', null]);
  await a.putKv('old', 'expired', 10);
  assert.equal(await b.takeKv('old', 10), null);
  const account = { id: 'a', ref: 'r', provider: 'claude', userId: 'user_a', labelSealed: '',
    fetcherDeviceId: null, fetcherSince: 0, lastUpload: 0 };
  await a.putAccount(account);
  assert.equal(await a.casFetcher('a', null, 'phone', 10), true);
  assert.equal(await b.casFetcher('a', null, 'pc', 11), false);
  const same = await b.putAccount({ ...account, id: 'duplicate' });
  assert.equal(same.id, 'a');
  assert.equal(same.fetcherDeviceId, 'phone');
  assert.equal(await a.putHistory('a', 100, 'first'), true);
  assert.equal(await b.putHistory('a', 100, 'second'), false);
  assert.deepEqual(await b.history('a', 0, 200), [{ bucket: 100, bodySealed: 'first' }]);
  await b.prune(91 * 86400000);
  assert.deepEqual(await a.history('a', 0, 200), []);
});

test('activity cannot recreate a revoked device or restore old agent permissions', async () => {
  const store = new D1Store(database());
  const t = setup(store);
  await t.device('user_a', 'android');
  const [device] = await store.devices('user_a');
  await store.deleteDevice(device.userId, device.id);
  assert.equal(await store.touchDevice(device), false);
  assert.equal(await store.deviceByTokenHash(device.tokenHash), null);
  const { token } = await connectAgent(t, 'user_a');
  const [grant] = await store.grants('user_a');
  await store.setGrantScopes({ ...grant, scopes: ['usage:read'] });
  await store.touchGrant(grant);
  assert.deepEqual((await store.grants('user_a'))[0].scopes, ['usage:read']);
  t.advance(91 * 86400000);
  assert.equal((await t.call('POST', '/mcp', token, {})).status, 401);
  await store.deleteGrant(grant.userId, grant.id);
  assert.equal(await store.touchGrant(grant), false);
});

test('Worker rejects missing configuration, unexpected origins and development logins', async () => {
  const env = { DB: database(), PUBLIC_ORIGIN: 'https://sync.test', CLERK_ISSUER: 'https://issuer.test',
    CLERK_PUBLISHABLE_KEY: 'example', SYNC_SECRET: 'x'.repeat(32) };
  const request = new Request('https://sync.test/healthz');
  assert.equal((await worker.fetch(request, { ...env, SYNC_SECRET: '' })).status, 503);
  assert.equal((await worker.fetch(new Request('https://other.test/'), env)).status, 421);
  assert.equal((await worker.fetch(request, env)).status, 200);
  const signIn = new Request('https://sync.test/v1/devices', { method: 'POST', headers: { authorization: 'Bearer dev:user_a' } });
  assert.equal((await worker.fetch(signIn, env)).status, 401);
});
