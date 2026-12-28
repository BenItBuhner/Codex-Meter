import { createApp } from './app.ts';
import { D1Store, type Database } from './d1.ts';
import { ClerkVerifier } from './identity.ts';

interface Env {
  DB: Database;
  PUBLIC_ORIGIN: string;
  CLERK_ISSUER: string;
  CLERK_PUBLISHABLE_KEY: string;
  SYNC_SECRET: string;
}

export default {
  async fetch(req: Request, env: Env) {
    if (!env.DB || !env.PUBLIC_ORIGIN?.startsWith('https://') ||
        !env.CLERK_ISSUER?.startsWith('https://') || !env.CLERK_PUBLISHABLE_KEY ||
        !env.SYNC_SECRET || env.SYNC_SECRET.length < 32) {
      return new Response('Connect is not configured.', { status: 503 });
    }
    if (new URL(req.url).origin !== env.PUBLIC_ORIGIN) {
      return new Response('Unknown origin.', { status: 421 });
    }
    const app = createApp({
      store: new D1Store(env.DB),
      verifier: new ClerkVerifier(env.CLERK_ISSUER, [env.PUBLIC_ORIGIN]),
      secret: env.SYNC_SECRET,
      clerkPublishableKey: env.CLERK_PUBLISHABLE_KEY,
    });
    return app.fetch(req);
  },
  async scheduled(_event: unknown, env: Env) {
    await new D1Store(env.DB).prune(Date.now());
  },
};
