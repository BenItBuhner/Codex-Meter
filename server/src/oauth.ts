// OAuth 2.1 for MCP clients: metadata, dynamic registration, consent with scope switches, PKCE code exchange.
// Client ids are self-contained (signed), so registration needs no storage.
import type { Store } from './store.ts';
import type { IdentityVerifier } from './identity.ts';
import { ALL_SCOPES, SCOPES, cleanScopes, type Scope } from './scopes.ts';
import { b64url, fromB64url, hmac, json, problem, randomToken, safeEqual, sha256 } from './util.ts';

export interface OAuthConfig {
  secret: string;
  clerkPublishableKey?: string;
  devAuth: boolean;
}

interface Client { n: string; r: string[] }

export class OAuth {
  private store: Store;
  private verifier: IdentityVerifier;
  private cfg: OAuthConfig;
  private now: () => number;
  constructor(store: Store, verifier: IdentityVerifier, cfg: OAuthConfig, now: () => number) { this.store = store; this.verifier = verifier; this.cfg = cfg; this.now = now; }

  metadata(origin: string) {
    return json({
      issuer: origin,
      authorization_endpoint: `${origin}/oauth/authorize`,
      token_endpoint: `${origin}/oauth/token`,
      registration_endpoint: `${origin}/oauth/register`,
      response_types_supported: ['code'],
      grant_types_supported: ['authorization_code'],
      code_challenge_methods_supported: ['S256'],
      token_endpoint_auth_methods_supported: ['none'],
      scopes_supported: ALL_SCOPES,
    });
  }

  resourceMetadata(origin: string) {
    return json({ resource: `${origin}/mcp`, authorization_servers: [origin], scopes_supported: ALL_SCOPES, bearer_methods_supported: ['header'] });
  }

  async register(req: Request) {
    const body = (await req.json().catch(() => null)) as { client_name?: string; redirect_uris?: string[] } | null;
    const uris = (body?.redirect_uris ?? []).filter((u) => typeof u === 'string' && okRedirect(u)).slice(0, 5);
    if (!uris.length) return problem(400, 'invalid_redirect_uri', 'Give at least one https or localhost redirect URI.');
    const c: Client = { n: String(body?.client_name ?? 'MCP client').slice(0, 60), r: uris };
    const payload = b64url(new TextEncoder().encode(JSON.stringify(c)));
    const client_id = `${payload}.${await hmac(this.cfg.secret, payload)}`;
    return json({ client_id, client_name: c.n, redirect_uris: uris, token_endpoint_auth_method: 'none', grant_types: ['authorization_code'], response_types: ['code'] }, 201);
  }

  private async client(id: string | null): Promise<Client | null> {
    if (!id) return null;
    const [payload, sig] = id.split('.');
    if (!payload || !sig || !safeEqual(sig, await hmac(this.cfg.secret, payload))) return null;
    try { return JSON.parse(new TextDecoder().decode(fromB64url(payload))); } catch { return null; }
  }

  async authorizePage(url: URL) {
    const p = url.searchParams;
    const client = await this.client(p.get('client_id'));
    const redirect = p.get('redirect_uri') ?? '';
    if (!client || !client.r.includes(redirect)) return problem(400, 'invalid_client', 'Unknown client or redirect URI.');
    if (p.get('response_type') !== 'code' || p.get('code_challenge_method') !== 'S256' || !p.get('code_challenge')) {
      return problem(400, 'invalid_request', 'Use response_type=code with an S256 code challenge.');
    }
    const asked = (p.get('scope') ?? '').split(' ').filter(Boolean);
    return new Response(consentHtml({ client: client.n, params: Object.fromEntries(p), asked, clerkKey: this.cfg.clerkPublishableKey, devAuth: this.cfg.devAuth }), {
      headers: { 'content-type': 'text/html; charset=utf-8', 'cache-control': 'no-store', 'x-frame-options': 'DENY', 'content-security-policy': "frame-ancestors 'none'" },
    });
  }

  async authorizeSubmit(req: Request) {
    const f = await req.formData();
    const get = (k: string) => (f.get(k) as string | null) ?? '';
    const client = await this.client(get('client_id'));
    const redirect = get('redirect_uri');
    if (!client || !client.r.includes(redirect)) return problem(400, 'invalid_client', 'Unknown client or redirect URI.');
    const back = new URL(redirect);
    if (get('state')) back.searchParams.set('state', get('state'));
    if (get('decision') !== 'allow') {
      back.searchParams.set('error', 'access_denied');
      return new Response(null, { status: 302, headers: { location: back.toString(), 'cache-control': 'no-store' } });
    }
    const userId = await this.verifier.verify(get('session'));
    if (!userId) return problem(401, 'sign_in_required', 'Sign in to Codex Meter to connect this agent.');
    const scopes = cleanScopes(ALL_SCOPES.filter((s) => SCOPES[s].locked || f.get(`scope_${s}`) === 'on'));
    const code = randomToken();
    await this.store.putKv(`code:${await sha256(code)}`, JSON.stringify({ userId, clientId: get('client_id'), clientName: client.n, redirect, challenge: get('code_challenge'), scopes }), this.now() + 60_000);
    back.searchParams.set('code', code);
    return new Response(null, { status: 302, headers: { location: back.toString(), 'cache-control': 'no-store' } });
  }

  async token(req: Request) {
    const f = await req.formData();
    const get = (k: string) => (f.get(k) as string | null) ?? '';
    if (get('grant_type') !== 'authorization_code') return json({ error: 'unsupported_grant_type' }, 400);
    const raw = await this.store.takeKv(`code:${await sha256(get('code'))}`, this.now());
    if (!raw) return json({ error: 'invalid_grant' }, 400);
    const c = JSON.parse(raw) as { userId: string; clientId: string; clientName: string; redirect: string; challenge: string; scopes: Scope[] };
    if (c.clientId !== get('client_id') || c.redirect !== get('redirect_uri')) return json({ error: 'invalid_grant' }, 400);
    if (!safeEqual(await sha256(get('code_verifier')), c.challenge)) return json({ error: 'invalid_grant', error_description: 'PKCE check failed' }, 400);
    const token = `cmm_${randomToken()}`;
    await this.store.putGrant({ id: randomToken(9), userId: c.userId, clientId: c.clientId, clientName: c.clientName, scopes: c.scopes, tokenHash: await sha256(token), created: this.now(), lastUsed: this.now() });
    return json({ access_token: token, token_type: 'Bearer', scope: c.scopes.join(' '), expires_in: 90 * 86400 });
  }
}

function okRedirect(u: string) {
  try {
    const x = new URL(u);
    return x.protocol === 'https:' || (x.protocol === 'http:' && (x.hostname === 'localhost' || x.hostname === '127.0.0.1'));
  } catch { return false; }
}

const esc = (s: string) => s.replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);

function consentHtml(o: { client: string; params: Record<string, string>; asked: string[]; clerkKey?: string; devAuth: boolean }) {
  const hidden = ['client_id', 'redirect_uri', 'state', 'code_challenge'].map((k) => `<input type="hidden" name="${k}" value="${esc(o.params[k] ?? '')}">`).join('');
  const rows = ALL_SCOPES.map((s) => {
    const meta = SCOPES[s];
    // Resets always start off, whatever the client asks for: the person has to switch them on here.
    const on = meta.locked || (s !== 'resets:use' && meta.default);
    const note = s === 'resets:use' ? '<span class="note">Lets the agent spend a saved reset. Off unless you turn it on.</span>' : meta.locked ? '<span class="note">Always on</span>' : '';
    return `<label class="row"><span><b>${esc(meta.label)}</b>${note}</span><input type="checkbox" role="switch" name="scope_${s}" ${on ? 'checked' : ''} ${meta.locked ? 'disabled checked' : ''}></label>`;
  }).join('');
  const signIn = o.clerkKey
    ? `<div id="clerk"></div><script async crossorigin="anonymous" data-clerk-publishable-key="${esc(o.clerkKey)}" src="https://cdn.jsdelivr.net/npm/@clerk/clerk-js@5/dist/clerk.browser.js" onload="(async()=>{await Clerk.load();if(!Clerk.user){Clerk.mountSignIn(document.getElementById('clerk'));return}document.getElementById('session').value=await Clerk.session.getToken();document.getElementById('who').textContent='Signed in'})()"></script>`
    : o.devAuth ? `<p class="note">Local test sign-in</p>` : '<p class="note">Sign-in is not configured on this server.</p>';
  return `<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Connect ${esc(o.client)} to Codex Meter</title>
<style>
:root{color-scheme:light dark;font-family:-apple-system,system-ui,Segoe UI,Roboto,sans-serif}
body{margin:0;display:grid;place-items:center;min-height:100vh;background:Canvas}
main{width:min(420px,92vw);padding:28px;border-radius:24px;background:color-mix(in srgb,CanvasText 4%,Canvas);box-shadow:0 10px 40px #0002}
h1{font-size:22px;margin:0 0 6px}p{margin:0 0 18px;opacity:.75}
.row{display:flex;justify-content:space-between;align-items:center;gap:16px;padding:14px 0;border-top:1px solid color-mix(in srgb,CanvasText 10%,transparent)}
.row span{display:flex;flex-direction:column;gap:2px}.note{font-size:13px;opacity:.65}
input[type=checkbox]{width:44px;height:26px;accent-color:#0a84ff}
.buttons{display:flex;gap:10px;margin-top:20px}button{flex:1;padding:12px;border-radius:14px;border:0;font-size:16px}
button[value=allow]{background:#0a84ff;color:#fff}button[value=deny]{background:color-mix(in srgb,CanvasText 10%,transparent);color:CanvasText}
</style></head><body><main>
<h1>Connect ${esc(o.client)}</h1><p>This agent will see usage for your Codex Meter accounts. It never sees your sign-ins.</p>
<form method="post" action="/oauth/authorize">${hidden}<input type="hidden" id="session" name="session" value="${o.devAuth && !o.clerkKey ? esc(o.params.dev_user ? `dev:${o.params.dev_user}` : '') : ''}">
${signIn}<span id="who"></span>${rows}
<div class="buttons"><button name="decision" value="deny">Cancel</button><button name="decision" value="allow">Allow</button></div>
</form></main></body></html>`;
}
