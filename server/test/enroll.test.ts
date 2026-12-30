import { test } from 'node:test';
import assert from 'node:assert/strict';
import { setup } from './helpers.ts';
import { enrollmentPage } from '../src/enroll.ts';
import { createApp } from '../src/app.ts';
import { MemoryStore } from '../src/store.ts';
import { DevVerifier } from '../src/identity.ts';
import { randomToken, sha256 } from '../src/util.ts';

function assertClerkCore3(html: string) {
  assert.match(html, /@clerk\/ui@1\/dist\/ui\.browser\.js/);
  assert.match(html, /@clerk\/clerk-js@6\/dist\/clerk\.browser\.js/);
  assert.match(html, /Clerk\.load\(\{ ui: \{ ClerkUI: window\.__internal_ClerkUICtor \} \}\)/);
  assert.doesNotMatch(html, /@clerk\/clerk-js@5/);
}

test('sign-in and consent pages load Clerk Core 3 with its UI bundle', async () => {
  const query = new URLSearchParams({ state: randomToken(), challenge: randomToken() });
  const page = enrollmentPage(new URL('https://sync.test/connect/android?' + query), 'pk_test_fixture');
  assert.equal(page.status, 200);
  assertClerkCore3(await page.text());

  const app = createApp({ store: new MemoryStore(), verifier: new DevVerifier(), secret: 'test-secret',
    clerkPublishableKey: 'pk_test_fixture' });
  const reg = await app.fetch(new Request('https://sync.test/oauth/register', {
    method: 'POST', headers: { 'content-type': 'application/json' },
    body: JSON.stringify({ client_name: 'Test agent', redirect_uris: ['http://localhost:9999/cb'] }),
  }));
  const { client_id } = await reg.json() as { client_id: string };
  const authorize = new URLSearchParams({ response_type: 'code', client_id, redirect_uri: 'http://localhost:9999/cb',
    code_challenge: randomToken(), code_challenge_method: 'S256', state: 'xyz', scope: 'usage:read' });
  const consent = await app.fetch(new Request('https://sync.test/oauth/authorize?' + authorize));
  assert.equal(consent.status, 200);
  assertClerkCore3(await consent.text());
});

test('only the initiating Android app can redeem an approved device once', async () => {
  const t = setup();
  const verifier = randomToken();
  const state = randomToken();
  const form = { session: 'dev:user_phone', state, challenge: await sha256(verifier), redirect_uri: 'https://other.test' };
  const approve = async () => {
    const r = await t.call('POST', '/connect/android', undefined, undefined, form);
    assert.equal(r.status, 303);
    const callback = new URL(r.headers.get('location')!);
    assert.equal(callback.protocol + '//' + callback.host + callback.pathname, 'dev.bennett.codexmeter://connect/complete');
    assert.equal(callback.searchParams.get('state'), state);
    assert.deepEqual([...callback.searchParams.keys()].sort(), ['code', 'state']);
    return callback.searchParams.get('code');
  };
  const exchange = (code: string | null, proof = verifier) =>
    t.call('POST', '/v1/android/exchange', undefined, { code, verifier: proof, platform: 'windows' });
  const code = await approve();
  const r = await exchange(code);
  assert.equal(r.status, 201);
  assert.equal(r.headers.get('cache-control'), 'no-store');
  assert.equal((await exchange(code)).status, 401);
  const result = await t.call('POST', '/v1/state', r.data.token, {});
  assert.equal(result.data.devices[0].platform, 'android');
  assert.equal((await exchange(await approve(), randomToken())).status, 401);
  const expired = await approve();
  t.advance(60_001);
  assert.equal((await exchange(expired)).status, 401);
});

test('approval requires a same-origin form, identity and well-formed challenge', async () => {
  const t = setup();
  const form = { session: 'dev:user_phone', state: randomToken(), challenge: randomToken() };
  const request = new Request('https://sync.test/connect/android', { method: 'POST',
    headers: { origin: 'https://other.test' }, body: new URLSearchParams(form) });
  assert.equal((await t.app.fetch(request)).status, 403);
  assert.equal((await t.call('POST', '/connect/android', undefined, undefined, { ...form, session: '' })).status, 401);
  assert.equal((await t.call('POST', '/connect/android', undefined, undefined, { ...form, challenge: '' })).status, 400);
});
