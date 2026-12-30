import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { stripTypeScriptTypes } from 'node:module';
import { Miniflare } from 'miniflare';
import { D1Store } from '../src/d1.ts';
import { setup, summary, connectAgent } from './helpers.ts';

test('Worker serves OAuth discovery and reads a device upload via MCP using the D1 binding', async t => {
  const origin = 'https://meter.example.com';
  const keys = await crypto.subtle.generateKey({ name: 'RSASSA-PKCS1-v1_5', modulusLength: 2048,
    publicExponent: new Uint8Array([1, 0, 1]), hash: 'SHA-256' }, true, ['sign', 'verify']);
  const jwk = await crypto.subtle.exportKey('jwk', keys.publicKey);
  const mf = new Miniflare({
    outboundService(request) {
      assert.equal(request.url, 'https://issuer.example.com/.well-known/jwks.json');
      return Response.json({ keys: [{ ...jwk, kid: 'test' }] });
    },
    modules: ['workers', 'enroll', 'app', 'd1', 'identity', 'sync', 'oauth', 'mcp', 'scopes', 'util', 'store', 'assets']
      .map(name => {
        const path = 'src/' + name + '.ts';
        return { type: 'ESModule' as const, path, contents: stripTypeScriptTypes(readFileSync(path, 'utf8')) };
      }),
    compatibilityDate: '2026-01-01',
    d1Databases: ['DB'],
    bindings: { PUBLIC_ORIGIN: origin, CLERK_ISSUER: 'https://issuer.example.com',
      CLERK_PUBLISHABLE_KEY: 'pk_test_fixture', SYNC_SECRET: 'x'.repeat(32) },
  });
  t.after(() => mf.dispose());
  const db = await mf.getD1Database('DB');
  const sql = readFileSync('migrations/0001_connect.sql', 'utf8').replace(/^--.*$/gm, '');
  await db.batch(sql.split(';').map(s => s.trim()).filter(Boolean).map(s => db.prepare(s)));
  // Seed through the test-only verifier. Only the production Worker serves requests below.
  const seed = setup(new D1Store(db));
  const device = await seed.device('user_a', 'android');
  const { token } = await connectAgent(seed, 'user_a');
  const post = async (path: string, bearer: string, body: unknown, method = 'POST') =>
    mf.dispatchFetch(origin + path, { method, headers: { authorization: 'Bearer ' + bearer,
      'content-type': 'application/json' }, body: JSON.stringify(body) });
  const query = new URLSearchParams({ state: 'a'.repeat(43), challenge: 'b'.repeat(43) });
  const enrollment = await mf.dispatchFetch(origin + '/connect/android?' + query);
  assert.equal(enrollment.status, 200);
  assert.equal(enrollment.headers.get('cache-control'), 'no-store');
  assert.equal(enrollment.headers.get('referrer-policy'), 'no-referrer');
  const enrollmentHtml = await enrollment.text();
  assert.match(enrollmentHtml, /@clerk\/ui@1\/dist\/ui\.browser\.js/);
  assert.match(enrollmentHtml, /@clerk\/clerk-js@6\/dist\/clerk\.browser\.js/);
  assert.doesNotMatch(enrollmentHtml, /@clerk\/clerk-js@5/);
  const rejected = await mf.dispatchFetch(origin + '/connect/android', {
    method: 'POST', headers: { origin }, body: new URLSearchParams({ ...Object.fromEntries(query), session: 'dev:user_a' }),
  });
  assert.equal(rejected.status, 401);
  // Exercise the actual Worker fetch receiver and Web Crypto, including the JWKS round trip.
  const part = (obj: object) => Buffer.from(JSON.stringify(obj)).toString('base64url');
  const unsigned = part({ alg: 'RS256', kid: 'test' }) + '.' + part({ sub: 'user_phone', azp: origin,
    iss: 'https://issuer.example.com', exp: Math.floor(Date.now() / 1000) + 60 });
  const signature = await crypto.subtle.sign('RSASSA-PKCS1-v1_5', keys.privateKey, Buffer.from(unsigned));
  const session = unsigned + '.' + Buffer.from(signature).toString('base64url');
  const approval = await mf.dispatchFetch(origin + '/connect/android', {
    method: 'POST', headers: { origin }, redirect: 'manual',
    body: new URLSearchParams({ ...Object.fromEntries(query), session }),
  });
  assert.equal(approval.status, 303);
  const discovery = await mf.dispatchFetch(origin + '/.well-known/oauth-authorization-server');
  assert.equal((await discovery.json()).issuer, origin);
  assert.equal((await post('/v1/devices', 'dev:user_a', { platform: 'android' })).status, 401);
  assert.equal((await post('/mcp', '', {})).status, 401);
  const state = await post('/v1/state', device.token, { held: [{ ref: 'acctA', provider: 'claude', healthy: true }] });
  assert.equal((await state.json()).accounts[0].youAreFetcher, true);
  const upload = await post('/v1/accounts/acctA/snapshot', device.token,
    { bodySealed: 'opaque', summary: summary(37) }, 'PUT');
  assert.equal(upload.status, 200);
  const usage = await post('/mcp', token, { jsonrpc: '2.0', id: 1, method: 'tools/call',
    params: { name: 'get_usage', arguments: {} } });
  assert.equal((await usage.json()).result.structuredContent.accounts[0].limits[0].usedPercent, 37);
  const request = await post('/v1/accounts/acctA/commands', device.token, { kind: 'refresh' });
  const { id } = await request.json();
  const live = await mf.dispatchFetch(origin + '/v1/live?wait=1', { headers: { authorization: 'Bearer ' + device.token } });
  assert.equal((await live.json()).commands[0].id, id);
  assert.equal((await post('/v1/commands/' + id + '/result', device.token, { ok: true })).status, 200);
  assert.equal((await seed.call('GET', '/v1/commands/' + id, device.token)).data.state, 'done');
});
