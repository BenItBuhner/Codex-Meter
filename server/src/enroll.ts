import type { Store } from './store.ts';
import { randomToken, sha256, problem, safeEqual } from './util.ts';

const valid = (value: unknown): value is string =>
  typeof value === 'string' && /^[A-Za-z0-9_-]{43}$/.test(value);

export function enrollmentPage(url: URL, key?: string) {
  const state = url.searchParams.get('state');
  const challenge = url.searchParams.get('challenge');
  if (!valid(state) || !valid(challenge)) return problem(400, 'invalid_request', 'Start again on your phone.');
  if (!key || !/^pk_(test|live)_[A-Za-z0-9_-]+$/.test(key)) {
    return problem(503, 'unavailable', 'Sign-in is not configured.');
  }
  return new Response(`<!doctype html><html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>Connect Codex Meter</title>
<style>body{font:1rem/1.5 system-ui;margin:8vh auto;padding:0 1rem;max-width:26rem;color-scheme:light dark}
button{background:#165ad7;color:white;font:inherit;padding:.8rem 1rem;border:0;border-radius:1rem;width:100%}</style>
</head><body><h1>Connect this phone</h1>
<p>Continue only if you started sign-in in Codex Meter on this Android phone. This lets the app manage your connected agents.</p>
<div id="login"></div><p id="message" role="status">Loading sign-in…</p>
<form method="post" action="/connect/android" hidden>
<input type="hidden" name="state" value="${state}"><input type="hidden" name="challenge" value="${challenge}">
<input type="hidden" name="session"><button>Connect this phone</button></form>
<script defer crossorigin="anonymous" src="https://cdn.jsdelivr.net/npm/@clerk/ui@1/dist/ui.browser.js"></script>
<script defer crossorigin="anonymous" data-clerk-publishable-key="${key}" src="https://cdn.jsdelivr.net/npm/@clerk/clerk-js@6/dist/clerk.browser.js"></script>
<script>
const message = document.getElementById('message'), form = document.forms[0];
async function start() {
  await Clerk.load({ ui: { ClerkUI: window.__internal_ClerkUICtor } });
  message.textContent = '';
  if (!Clerk.session) {
    Clerk.mountSignIn(document.getElementById('login'), {
      routing: 'hash', forceRedirectUrl: location.origin + location.pathname + location.search,
      signUpForceRedirectUrl: location.origin + location.pathname + location.search
    });
    return;
  }
  const id = Clerk.session.id;
  message.textContent = 'Signed in as ' + (Clerk.user.primaryEmailAddress?.emailAddress || Clerk.user.fullName || 'your account');
  form.hidden = false;
  form.onsubmit = async event => {
    event.preventDefault();
    try {
      if (Clerk.session?.id !== id) throw Error();
      const token = await Clerk.session.getToken();
      if (!token || Clerk.session?.id !== id) throw Error();
      form.elements.session.value = token;
      form.submit();
    } catch { message.textContent = 'Sign in again from your phone.'; }
  };
}
window.addEventListener('load', () => {
  start().catch(() => { message.textContent = 'Could not load sign-in. Try again from your phone.'; });
});
</script></body></html>`, { headers: { 'content-type': 'text/html; charset=utf-8', 'cache-control': 'no-store',
    'referrer-policy': 'no-referrer', 'content-security-policy': "frame-ancestors 'none'; base-uri 'none'" } });
}

export async function approve(store: Store, userId: string, form: FormData, now: number) {
  const state = form.get('state');
  const challenge = form.get('challenge');
  if (!valid(state) || !valid(challenge)) return problem(400, 'invalid_request', 'Start again on your phone.');
  const code = randomToken();
  await store.putKv('android:' + await sha256(code), JSON.stringify({ userId, challenge }), now + 60_000);
  return new Response(null, { status: 303, headers: {
    location: 'dev.bennett.codexmeter://connect/complete?state=' + state + '&code=' + code,
    'cache-control': 'no-store', 'referrer-policy': 'no-referrer',
  } });
}

export async function redeem(store: Store, code: unknown, verifier: unknown, now: number) {
  if (!valid(code) || !valid(verifier)) return null;
  const raw = await store.takeKv('android:' + await sha256(code), now);
  if (!raw) return null;
  const record = JSON.parse(raw);
  return safeEqual(await sha256(verifier), record.challenge) ? record.userId as string : null;
}
