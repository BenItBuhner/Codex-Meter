// OAuth 2.1 for MCP clients: metadata, dynamic registration, consent with scope switches, PKCE code exchange.
// Client ids are self-contained (signed), so registration needs no storage.
import type { Store } from './store.ts';
import type { IdentityVerifier } from './identity.ts';
import { ALL_SCOPES, SCOPES, cleanScopes, type Scope } from './scopes.ts';
import { ICON_DARK, ICON_LIGHT } from './assets.ts';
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
    return meta.locked
      ? `<div class="row"><span class="title">${esc(meta.label)}</span><span class="value">Always</span></div>`
      : `<label class="row"><span class="title">${esc(meta.label)}</span><input type="checkbox" class="switch" name="scope_${s}" ${on ? 'checked' : ''}></label>`;
  }).join('');
  const devUser = o.devAuth && !o.clerkKey && o.params.dev_user ? o.params.dev_user : '';
  const devName = devUser ? String(o.params.dev_name || devUser).slice(0, 40) : '';
  const account = o.clerkKey
    ? `<div id="clerk"></div><p id="status" role="status">Loading sign-in?</p>
<script defer crossorigin="anonymous" src="https://cdn.jsdelivr.net/npm/@clerk/ui@1/dist/ui.browser.js"></script>
<script defer crossorigin="anonymous" data-clerk-publishable-key="${esc(o.clerkKey)}" src="https://cdn.jsdelivr.net/npm/@clerk/clerk-js@6/dist/clerk.browser.js"></script>
<script>
window.addEventListener('load', async () => {
  const status = document.getElementById('status');
  const form = document.getElementById('consent');
  const allow = form.querySelector('.allow');
  try {
    await Clerk.load({ ui: { ClerkUI: window.__internal_ClerkUICtor } });
    status.textContent = '';
    if (!Clerk.session) {
      const back = location.origin + location.pathname + location.search;
      Clerk.mountSignIn(document.getElementById('clerk'), { routing: 'hash', forceRedirectUrl: back, signUpForceRedirectUrl: back });
      return;
    }
    const id = Clerk.session.id;
    document.getElementById('who').textContent = Clerk.user.primaryEmailAddress?.emailAddress || Clerk.user.firstName || 'Your account';
    form.onsubmit = async event => {
      if (event.submitter !== allow) return;
      event.preventDefault();
      allow.disabled = true;
      try {
        if (Clerk.session?.id !== id) throw Error();
        const token = await Clerk.session.getToken();
        if (!token || Clerk.session?.id !== id) throw Error();
        document.getElementById('session').value = token;
        const decision = document.createElement('input');
        decision.type = 'hidden';
        decision.name = 'decision';
        decision.value = 'allow';
        form.appendChild(decision);
        form.submit();
      } catch { status.textContent = 'Sign in again to continue.'; }
    };
    allow.disabled = false;
  } catch { status.textContent = 'Could not load sign-in. Reload to try again.'; }
});
</script>`
    : '';
  return `<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover"><title>Connect ${esc(o.client)} to Codex Meter</title>
<style>
:root{color-scheme:light dark;--bg:#f2f2f7;--card:#fff;--text:#000;--sub:#3c3c4399;--sep:#3c3c4329;--blue:#007aff;--green:#34c759;--off:#e9e9eb}
@media (prefers-color-scheme:dark){:root{--bg:#000;--card:#1c1c1e;--text:#fff;--sub:#ebebf599;--sep:#54545899;--blue:#0a84ff;--green:#30d158;--off:#39393d}}
*{box-sizing:border-box}
body{margin:0;min-height:100vh;background:var(--bg);color:var(--text);font:17px/1.3 -apple-system,BlinkMacSystemFont,"SF Pro Text","Segoe UI",Roboto,sans-serif;-webkit-font-smoothing:antialiased;display:flex;justify-content:center}
main{width:100%;max-width:440px;padding:56px 20px 32px;display:flex;flex-direction:column}
.icon{width:76px;height:76px;border-radius:17px;align-self:center;box-shadow:0 4px 16px #0000001f}
.icon.dark{display:none}@media (prefers-color-scheme:dark){.icon.light{display:none}.icon.dark{display:block}}
h1{font-size:24px;line-height:1.2;font-weight:700;text-align:center;margin:18px 8px 8px;letter-spacing:-.3px}
.lead{font-size:15px;color:var(--sub);text-align:center;margin:0 12px 28px}
.header{font-size:13px;color:var(--sub);margin:0 16px 7px}
.group{background:var(--card);border-radius:12px;overflow:hidden}
.row{display:flex;align-items:center;justify-content:space-between;gap:12px;min-height:50px;padding:0 16px;position:relative}
.row+.row::before{content:"";position:absolute;top:0;left:16px;right:0;height:.5px;background:var(--sep)}
.title{font-size:17px}.value{color:var(--sub)}
.footer{font-size:13px;color:var(--sub);margin:7px 16px 24px;line-height:1.35}
.who{display:flex;align-items:center;gap:12px;padding:10px 16px}
.avatar{width:36px;height:36px;border-radius:50%;background:linear-gradient(#a2a2a7,#6c6c70);color:#fff;font-weight:600;display:grid;place-items:center;font-size:16px}
.who small{display:block;font-size:13px;color:var(--sub)}
.switch{appearance:none;-webkit-appearance:none;width:51px;height:31px;border-radius:16px;background:var(--off);position:relative;cursor:pointer;transition:background .2s;flex:none;margin:0}
.switch::after{content:"";position:absolute;top:2px;left:2px;width:27px;height:27px;border-radius:50%;background:#fff;box-shadow:0 3px 8px #00000026,0 1px 1px #00000029;transition:transform .2s}
.switch:checked{background:var(--green)}.switch:checked::after{transform:translateX(20px)}
.switch:disabled{opacity:.5;cursor:default}
.actions{margin-top:auto;padding-top:12px;display:flex;flex-direction:column;gap:6px}
button{font:inherit;font-weight:600;border:0;border-radius:14px;height:50px;cursor:pointer}
.allow{background:var(--blue);color:#fff}.cancel{background:none;color:var(--blue);font-weight:400}
</style></head><body><main>
<img class="icon light" alt="" src="${ICON_LIGHT}"><img class="icon dark" alt="" src="${ICON_DARK}">
<h1>${esc(o.client)} wants to see your usage</h1>
<p class="lead">It reads usage limits from Codex Meter. Your sign-ins stay on your devices.</p>
${account}<form id="consent" method="post" action="/oauth/authorize">${hidden}<input type="hidden" id="session" name="session" value="${devUser ? esc(`dev:${devUser}`) : ''}">
${o.clerkKey || devUser ? `<div class="group"><div class="who"><div class="avatar">${esc(devName.slice(0, 1).toUpperCase() || 'Â·')}</div><div><span id="who">${esc(devName)}</span><small>Codex Meter account</small></div></div></div><div class="footer"></div>` : ''}
<div class="header">Allow</div>
<div class="group">${rows}</div>
<div class="footer">Without reset credits, the agent is told they're off and nothing is spent. Change this anytime in Settings, Connected agents.</div>
<div class="actions"><button class="allow" name="decision" value="allow"${o.clerkKey ? ' disabled' : ''}>Allow</button><button class="cancel" name="decision" value="deny">Cancel</button></div>
</form></main></body></html>`;
}
