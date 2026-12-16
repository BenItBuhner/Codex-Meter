// Plain Node host (self-hosting, local demo). Uses the same fetch handler as Workers and Vercel.
import { createServer } from 'node:http';
import { createApp } from './app.ts';
import { MemoryStore } from './store.ts';
import { ClerkVerifier, DevVerifier } from './identity.ts';

const port = Number(process.env.PORT ?? 8787);
const devAuth = process.env.SYNC_DEV_AUTH === '1';
if (!process.env.CLERK_ISSUER && !devAuth) throw new Error('Set CLERK_ISSUER (or SYNC_DEV_AUTH=1 for local testing).');
const app = createApp({
  store: new MemoryStore(),
  verifier: process.env.CLERK_ISSUER ? new ClerkVerifier(process.env.CLERK_ISSUER, (process.env.CLERK_AUTHORIZED_PARTIES ?? '').split(',').filter(Boolean)) : new DevVerifier(),
  secret: process.env.SYNC_SECRET ?? (devAuth ? 'dev-secret' : (() => { throw new Error('Set SYNC_SECRET.'); })()),
  clerkPublishableKey: process.env.CLERK_PUBLISHABLE_KEY,
  devAuth,
});

createServer(async (req, res) => {
  const chunks: Buffer[] = [];
  for await (const c of req) chunks.push(c as Buffer);
  const request = new Request(`http://${req.headers.host ?? 'localhost'}${req.url}`, {
    method: req.method,
    headers: req.headers as Record<string, string>,
    body: req.method === 'GET' || req.method === 'HEAD' ? undefined : Buffer.concat(chunks),
  });
  const response = await app.fetch(request);
  res.writeHead(response.status, Object.fromEntries(response.headers));
  res.end(Buffer.from(await response.arrayBuffer()));
}).listen(port, () => console.log(`codex-meter-sync on http://localhost:${port}`));
