// The whole server as one fetch handler: (Request) => Response. Hosts wrap it (node.ts, workers.ts, vercel.ts).
import type { Device, Store } from './store.ts';
import type { IdentityVerifier } from './identity.ts';
import { enrollmentPage, approve, redeem } from './enroll.ts';
import { Sync, type HeldAccount } from './sync.ts';
import { OAuth } from './oauth.ts';
import { Mcp } from './mcp.ts';
import { cleanScopes } from './scopes.ts';
import { PLATFORMS, json, problem, randomToken, sha256 } from './util.ts';

export interface AppOptions {
  store: Store;
  verifier: IdentityVerifier;
  secret: string; // signs OAuth client ids; set SYNC_SECRET in production
  clerkPublishableKey?: string;
  devAuth?: boolean;
  now?: () => number;
  longPollMs?: number;
  commandWaitMs?: number;
}

const MAX_BODY = 256 * 1024;

export function createApp(o: AppOptions) {
  const now = o.now ?? Date.now;
  const sync = new Sync(o.store, now);
  const oauth = new OAuth(o.store, o.verifier, { secret: o.secret, clerkPublishableKey: o.clerkPublishableKey, devAuth: !!o.devAuth }, now);
  const mcp = new Mcp(o.store, sync, now, o.commandWaitMs);
  const longPollMs = o.longPollMs ?? 25_000;

  const bearer = (req: Request) => /^Bearer (.+)$/.exec(req.headers.get('authorization') ?? '')?.[1] ?? '';
  async function device(req: Request): Promise<Device | null> {
    const t = bearer(req);
    return t.startsWith('cmd_') ? o.store.deviceByTokenHash(await sha256(t)) : null;
  }
  async function body<T>(req: Request): Promise<T | null> {
    const len = Number(req.headers.get('content-length') ?? 0);
    if (len > MAX_BODY) return null;
    const text = await req.text();
    if (text.length > MAX_BODY) return null;
    try { return JSON.parse(text) as T; } catch { return null; }
  }

  async function route(req: Request): Promise<Response> {
    const url = new URL(req.url);
    const origin = url.origin;
    const p = url.pathname;
    const m = req.method;

    if (p === '/' || p === '/healthz') return json({ ok: true, service: 'codex-meter-sync' });
    if (p === '/.well-known/oauth-authorization-server') return oauth.metadata(origin);
    if (p.startsWith('/.well-known/oauth-protected-resource')) return oauth.resourceMetadata(origin);
    if (p === '/oauth/register' && m === 'POST') return oauth.register(req);
    if (p === '/oauth/authorize' && m === 'GET') return oauth.authorizePage(url);
    if (p === '/oauth/authorize' && m === 'POST') return oauth.authorizeSubmit(req);
    if (p === '/oauth/token' && m === 'POST') return oauth.token(req);

    if (p === '/mcp') {
      const t = bearer(req);
      const grant = t.startsWith('cmm_') ? await o.store.grantByTokenHash(await sha256(t)) : null;
      if (!grant || now() >= grant.created + 90 * 86400_000) return new Response(JSON.stringify({ error: 'invalid_token' }), { status: 401, headers: { 'content-type': 'application/json', 'www-authenticate': `Bearer resource_metadata="${origin}/.well-known/oauth-protected-resource"` } });
      if (m === 'POST') return mcp.handle(req, grant);
      if (m === 'DELETE') return new Response(null, { status: 204 });
      return new Response(null, { status: 405, headers: { allow: 'POST, DELETE' } });
    }

    if (p === '/connect/android' && m === 'GET') return enrollmentPage(url, o.clerkPublishableKey);
    if (p === '/connect/android' && m === 'POST') {
      if (req.headers.get('origin') !== origin) return problem(403, 'invalid_origin', 'Start again on your phone.');
      const form = await req.formData();
      const owner = await o.verifier.verify(String(form.get('session') ?? ''));
      if (!owner) return problem(401, 'sign_in_required', 'Sign in again.');
      return approve(o.store, owner, form, now());
    }
    if ((p === '/v1/devices' || p === '/v1/android/exchange') && m === 'POST') {
      const exchange = p === '/v1/android/exchange';
      const input = await body<{ platform?: string; nameSealed?: string; code?: string; verifier?: string }>(req);
      const userId = exchange ? await redeem(o.store, input?.code, input?.verifier, now()) : await o.verifier.verify(bearer(req));
      if (!userId) return problem(401, 'sign_in_required', 'Sign in again.');
      const b = exchange ? { platform: 'android', nameSealed: '' } : input;
      if (!b || !PLATFORMS.includes(b.platform as never)) return problem(400, 'bad_request', 'platform must be one of ' + PLATFORMS.join(', '));
      const token = `cmd_${randomToken()}`;
      const d: Device = { id: randomToken(9), userId, platform: b.platform as Device['platform'], nameSealed: String(b.nameSealed ?? '').slice(0, 512), tokenHash: await sha256(token), lastSeen: now(), created: now() };
      await o.store.putDevice(d);
      const response = json({ deviceId: d.id, token }, 201);
      response.headers.set('cache-control', 'no-store');
      return response;
    }

    const dev = await device(req);
    if (!dev) return problem(401, 'device_signed_out', 'This device is signed out of sync.');

    if (p === '/v1/state') {
      const b = m === 'POST' ? await body<{ held?: HeldAccount[] }>(req) : {};
      if (b === null) return problem(400, 'bad_request', 'Body must be JSON.');
      const held = Array.isArray(b.held) ? b.held.slice(0, 64).filter((x) => typeof x?.ref === 'string' && typeof x?.provider === 'string').map((x) => ({ ref: x.ref.slice(0, 64), provider: x.provider.slice(0, 24).toLowerCase(), labelSealed: x.labelSealed?.slice(0, 512), healthy: x.healthy !== false, cadenceMs: Math.max(60_000, Math.min(3_600_000, Number(x.cadenceMs) || 300_000)) })) : undefined;
      const state = await sync.checkIn(dev, held);
      return state ? json(state) : problem(401, 'device_signed_out', 'This device is signed out of sync.');
    }

    const acct = /^\/v1\/accounts\/([A-Za-z0-9_-]{1,64})\/(snapshot|history|commands)$/.exec(p);
    if (acct) {
      const [, ref, what] = acct;
      if (what === 'snapshot' && m === 'PUT') {
        const b = await body<{ takenAt?: number; bodySealed?: string; summary?: any }>(req);
        if (!b || typeof b.bodySealed !== 'string') return problem(400, 'bad_request', 'bodySealed is required.');
        const r = await sync.upload(dev, ref, Number(b.takenAt) || now(), b.bodySealed, b.summary ?? null);
        return r.ok ? json({ ok: true, youAreFetcher: true }) : problem(r.status, r.code, r.code === 'not_fetcher' ? 'Another device fetches this account.' : 'Account not found on this device.', { fetcher: (r as any).fetcher ?? null });
      }
      if (what === 'history' && m === 'POST') {
        const b = await body<{ points?: { at: number; bodySealed: string }[] }>(req);
        const added = await sync.backfill(dev, ref, Array.isArray(b?.points) ? b!.points.filter((x) => typeof x?.at === 'number' && typeof x?.bodySealed === 'string') : []);
        return added === null ? problem(404, 'unknown_account', 'Unknown account.') : json({ added });
      }
      if (what === 'commands' && m === 'POST') {
        const b = await body<{ kind?: string }>(req);
        if (b?.kind !== 'refresh' && b?.kind !== 'use_reset') return problem(400, 'bad_request', 'kind must be refresh or use_reset.');
        const c = await sync.request(dev.userId, ref, b.kind, `device:${dev.id}`);
        if (!c) return problem(404, 'unknown_account', 'Unknown account.');
        return json({ id: c.id, state: c.state, target: c.targetDeviceId, result: c.result ?? null }, 202);
      }
      if (what === 'history' && m === 'GET') {
        const a = await o.store.accountByRef(dev.userId, ref);
        if (!a) return problem(404, 'unknown_account', 'Unknown account.');
        const from = Number(url.searchParams.get('from')) || now() - 7 * 86400_000;
        return json({ points: await o.store.history(a.id, from, now()) });
      }
    }

    const cmd = /^\/v1\/commands\/([A-Za-z0-9_-]{1,32})(\/result)?$/.exec(p);
    if (cmd) {
      if (cmd[2] && m === 'POST') {
        const b = await body<{ ok?: boolean; result?: string }>(req);
        return (await sync.complete(dev, cmd[1], b?.ok === true, b?.result)) ? json({ ok: true }) : problem(404, 'unknown_command', 'Not your command.');
      }
      const c = await o.store.command(cmd[1]);
      if (!c || c.userId !== dev.userId) return problem(404, 'unknown_command', 'Unknown command.');
      const wait = Math.min(Number(url.searchParams.get('wait')) || 0, 25) * 1000;
      const done = wait && (c.state === 'pending' || c.state === 'delivered') ? await sync.await(c.id, wait) : c;
      return json({ id: c.id, state: done!.state, result: done!.result ?? null });
    }

    if (p === '/v1/live' && m === 'GET') {
      // Long-poll: returns as soon as a command for this device arrives, or empty after the wait.
      const end = now() + Math.min(Number(url.searchParams.get('wait')) * 1000 || longPollMs, longPollMs);
      for (;;) {
        dev.lastSeen = now();
        if (!await o.store.touchDevice(dev)) return problem(401, 'device_signed_out', 'This device is signed out of sync.');
        const commands = await sync.pendingFor(dev.id);
        if (commands.length || now() >= end) return json({ commands });
        await sync.signal.wait(Math.min(end - now(), 1000));
      }
    }

    const devDel = /^\/v1\/devices\/([A-Za-z0-9_-]{1,32})$/.exec(p);
    if (devDel && m === 'DELETE') return (await o.store.deleteDevice(dev.userId, devDel[1])) ? new Response(null, { status: 204 }) : problem(404, 'unknown_device', 'Unknown device.');

    if (p === '/v1/agents' && m === 'GET') {
      return json({ agents: (await o.store.grants(dev.userId)).map((g) => ({ id: g.id, name: g.clientName, scopes: g.scopes, created: g.created, lastUsed: g.lastUsed })) });
    }
    const ag = /^\/v1\/agents\/([A-Za-z0-9_-]{1,32})$/.exec(p);
    if (ag) {
      const g = (await o.store.grants(dev.userId)).find((x) => x.id === ag[1]);
      if (!g) return problem(404, 'unknown_agent', 'Unknown agent.');
      if (m === 'DELETE') { await o.store.deleteGrant(dev.userId, g.id); return new Response(null, { status: 204 }); }
      if (m === 'PATCH') {
        const b = await body<{ scopes?: string[] }>(req);
        if (!Array.isArray(b?.scopes)) return problem(400, 'bad_request', 'scopes must be a list.');
        g.scopes = cleanScopes(b!.scopes);
        if (!await o.store.setGrantScopes(g)) return problem(404, 'unknown_agent', 'Unknown agent.');
        return json({ id: g.id, scopes: g.scopes });
      }
    }
    return problem(404, 'not_found', 'Not found.');
  }

  return {
    sync,
    async fetch(req: Request): Promise<Response> {
      try {
        const res = await route(req);
        res.headers.set('strict-transport-security', 'max-age=63072000');
        res.headers.set('x-content-type-options', 'nosniff');
        return res;
      } catch (e) {
        // Never echo bodies or secrets; log only the error class and path.
        console.error('sync error', (e as Error)?.name, new URL(req.url).pathname);
        return problem(500, 'server_error', 'Something went wrong. Try again.');
      }
    },
  };
}
