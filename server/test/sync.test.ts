import { test } from 'node:test';
import assert from 'node:assert/strict';
import { setup, summary } from './helpers.ts';

const held = (healthy = true) => ({ held: [{ ref: 'acctA', provider: 'claude', labelSealed: 'L', healthy }] });

test('device sign-in needs a verified session', async () => {
  const t = setup();
  assert.equal((await t.call('POST', '/v1/devices', 'dev:nobody!', { platform: 'android' })).status, 401);
  assert.equal((await t.call('POST', '/v1/devices', 'dev:user_a', { platform: 'toaster' })).status, 400);
  const d = await t.device('user_a', 'android');
  assert.match(d.token, /^cmd_/);
  assert.equal((await t.call('GET', '/v1/state', 'cmd_wrong')).status, 401);
});

test('one fetcher per account; others are refused while it is healthy', async () => {
  const t = setup();
  const phone = await t.device('user_a', 'android');
  const pc = await t.device('user_a', 'windows');
  const s1 = await t.call('POST', '/v1/state', phone.token, held());
  assert.equal(s1.data.accounts[0].youAreFetcher, true);
  const s2 = await t.call('POST', '/v1/state', pc.token, held());
  assert.equal(s2.data.accounts[0].youAreFetcher, false);
  assert.equal((await t.call('PUT', '/v1/accounts/acctA/snapshot', phone.token, { bodySealed: 'b1', summary: summary(20) })).status, 200);
  const r = await t.call('PUT', '/v1/accounts/acctA/snapshot', pc.token, { bodySealed: 'b2' });
  assert.equal(r.status, 409);
  assert.equal(r.data.fetcher, phone.deviceId);
});

test('a stale fetcher is replaced and history stays continuous', async () => {
  const t = setup();
  const phone = await t.device('user_a', 'android');
  const pc = await t.device('user_a', 'linux');
  await t.call('POST', '/v1/state', phone.token, held());
  await t.call('POST', '/v1/state', pc.token, held());
  await t.call('PUT', '/v1/accounts/acctA/snapshot', phone.token, { bodySealed: 'p1' });
  t.advance(11 * 60_000); // phone goes quiet for longer than twice its 5-minute cadence
  const s = await t.call('POST', '/v1/state', pc.token, held());
  assert.equal(s.data.accounts[0].youAreFetcher, true);
  assert.equal((await t.call('PUT', '/v1/accounts/acctA/snapshot', pc.token, { bodySealed: 'c1' })).status, 200);
  // The phone comes back and gap-fills what it saw offline; duplicates are ignored.
  const back = await t.call('POST', '/v1/accounts/acctA/history', phone.token, { points: [{ at: t.now() - 6 * 60_000, bodySealed: 'gap' }, { at: t.now(), bodySealed: 'dup' }] });
  assert.equal(back.data.added, 1);
  const h = await t.call('GET', '/v1/accounts/acctA/history', pc.token);
  assert.deepEqual(h.data.points.map((x: any) => x.bodySealed), ['p1', 'gap', 'c1']);
  assert.equal((await t.call('PUT', '/v1/accounts/acctA/snapshot', phone.token, { bodySealed: 'p2' })).status, 409);
});

test('a fetcher that loses the account hands over at once', async () => {
  const t = setup();
  const pc = await t.device('user_a', 'windows');
  const phone = await t.device('user_a', 'android');
  await t.call('POST', '/v1/state', pc.token, held());
  await t.call('POST', '/v1/state', phone.token, held());
  await t.call('POST', '/v1/state', pc.token, { held: [] }); // signed out of the account on the PC
  const s = await t.call('POST', '/v1/state', phone.token, held());
  assert.equal(s.data.accounts[0].youAreFetcher, true);
  assert.equal(s.data.accounts[0].fetcher, phone.deviceId);
});

test('desktops are preferred as fetcher', async () => {
  const t = setup();
  const iphone = await t.device('user_a', 'ios');
  const mac = await t.device('user_a', 'macos');
  await t.call('POST', '/v1/state', mac.token, held());
  await t.call('POST', '/v1/state', iphone.token, held());
  const s = await t.call('POST', '/v1/state', iphone.token, held());
  assert.equal(s.data.accounts[0].fetcher, mac.deviceId);
});

test('pull-to-refresh on a device without the account is relayed to the fetcher', async () => {
  const t = setup();
  const pc = await t.device('user_a', 'windows');
  const tablet = await t.device('user_a', 'android');
  await t.call('POST', '/v1/state', pc.token, held());
  await t.call('POST', '/v1/state', tablet.token, { held: [] });
  const live = t.call('GET', '/v1/live?wait=2', pc.token);
  const ask = await t.call('POST', '/v1/accounts/acctA/commands', tablet.token, { kind: 'refresh' });
  assert.equal(ask.status, 202);
  const got = await live;
  assert.equal(got.data.commands[0].kind, 'refresh');
  assert.equal(got.data.commands[0].ref, 'acctA');
  const waiting = t.call('GET', `/v1/commands/${ask.data.id}?wait=2`, tablet.token);
  await t.call('PUT', '/v1/accounts/acctA/snapshot', pc.token, { bodySealed: 'fresh', summary: summary(30) });
  await t.call('POST', `/v1/commands/${ask.data.id}/result`, pc.token, { ok: true });
  assert.equal((await waiting).data.state, 'done');
  const s = await t.call('POST', '/v1/state', tablet.token, { held: [] });
  assert.equal(s.data.accounts[0].snapshot.bodySealed, 'fresh');
  assert.equal(s.data.accounts[0].youHold, false);
});

test('users never see each other', async () => {
  const t = setup();
  const a = await t.device('user_a', 'android');
  const b = await t.device('user_b', 'android');
  await t.call('POST', '/v1/state', a.token, held());
  const s = await t.call('POST', '/v1/state', b.token, {});
  assert.equal(s.data.accounts.length, 0);
  assert.equal((await t.call('PUT', '/v1/accounts/acctA/snapshot', b.token, { bodySealed: 'x' })).status, 404);
});

test('the summary keeps only numbers and short names', async () => {
  const t = setup();
  const d = await t.device('user_a', 'linux');
  await t.call('POST', '/v1/state', d.token, held());
  await t.call('PUT', '/v1/accounts/acctA/snapshot', d.token, { bodySealed: 'b', summary: { windows: [{ name: 'me@example.com <Max plan>', usedPercent: 140, email: 'x' }], plan: 'Max', resetCredits: 3 } });
  const a = (await t.app.sync['store'].accounts('user_a'))[0];
  const snap = await t.app.sync['store'].latest(a.id);
  assert.deepEqual(snap!.summary, { windows: [{ name: 'meexamplecom Max plan', usedPercent: 100, resetsAt: null }], resetCredits: 3 });
});
