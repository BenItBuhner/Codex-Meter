// Cloudflare Workers entry. Stage 5 swaps MemoryStore for the D1 adapter (one isolate's memory is not durable).
import { createApp } from './app.ts';
import { MemoryStore } from './store.ts';
import { ClerkVerifier } from './identity.ts';

interface Env { CLERK_ISSUER: string; CLERK_PUBLISHABLE_KEY?: string; CLERK_AUTHORIZED_PARTIES?: string; SYNC_SECRET: string }
let app: ReturnType<typeof createApp> | null = null;

export default {
  fetch(req: Request, env: Env) {
    app ??= createApp({ store: new MemoryStore(), verifier: new ClerkVerifier(env.CLERK_ISSUER, (env.CLERK_AUTHORIZED_PARTIES ?? '').split(',').filter(Boolean)), secret: env.SYNC_SECRET, clerkPublishableKey: env.CLERK_PUBLISHABLE_KEY });
    return app.fetch(req);
  },
};
