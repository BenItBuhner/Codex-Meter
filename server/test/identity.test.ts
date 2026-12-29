import { test } from 'node:test';
import assert from 'node:assert/strict';
import { ClerkVerifier } from '../src/identity.ts';
import { b64url } from '../src/util.ts';

test('Clerk session tokens are checked against the JWKS, issuer and expiry', async () => {
  const kp = (await crypto.subtle.generateKey({ name: 'RSASSA-PKCS1-v1_5', modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: 'SHA-256' }, true, ['sign', 'verify'])) as CryptoKeyPair;
  const jwk = (await crypto.subtle.exportKey('jwk', kp.publicKey)) as JsonWebKey;
  const iss = 'https://clerk.example.test';
  const fakeFetch = (async () => new Response(JSON.stringify({ keys: [{ ...jwk, kid: 'k1' }] }))) as typeof fetch;
  const v = new ClerkVerifier(iss, ['https://app.example'], fakeFetch);
  const sign = async (claims: object, kid = 'k1') => {
    const h = b64url(new TextEncoder().encode(JSON.stringify({ alg: 'RS256', kid })));
    const c = b64url(new TextEncoder().encode(JSON.stringify(claims)));
    const sig = new Uint8Array(await crypto.subtle.sign('RSASSA-PKCS1-v1_5', kp.privateKey, new TextEncoder().encode(`${h}.${c}`)));
    return `${h}.${c}.${b64url(sig)}`;
  };
  const t = Math.floor(Date.now() / 1000);
  assert.equal(await v.verify(await sign({ sub: 'user_1', iss, exp: t + 60, azp: 'https://app.example' })), 'user_1');
  assert.equal(await v.verify(await sign({ sub: 'user_1', iss, exp: t - 60, azp: 'https://app.example' })), null);
  assert.equal(await v.verify(await sign({ sub: 'user_1', iss: 'https://evil', exp: t + 60, azp: 'https://app.example' })), null);
  assert.equal(await v.verify(await sign({ sub: 'user_1', iss, exp: t + 60, azp: 'https://evil' })), null);
  assert.equal(await v.verify(await sign({ sub: 'user_1', iss, exp: t + 60 })), null);
  const good = await sign({ sub: 'user_1', iss, exp: t + 60, azp: 'https://app.example' });
  assert.equal(await v.verify(good.slice(0, -4) + 'AAAA'), null);
});
