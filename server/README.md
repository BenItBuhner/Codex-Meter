# Codex Meter sync server

The thin sync service from [docs/sync/DESIGN.md](../docs/sync/DESIGN.md): devices upload sealed usage snapshots, the server picks one fetcher per account and hands over when it goes quiet, relays refresh and reset requests, and serves an MCP endpoint with OAuth.

No dependencies. Node 22.18+ runs the TypeScript directly.

```
cd server
npm test                                   # node:test suite
SYNC_DEV_AUTH=1 npm start                  # local server on :8787, "dev:user_x" sign-in
CLERK_ISSUER=https://clerk.example SYNC_SECRET=... npm start
```

The core is one `fetch(Request) => Response` handler (`src/app.ts`). Hosts: `src/node.ts`, `src/workers.ts` (Cloudflare), `src/vercel.ts`. Storage is `MemoryStore` for now; the D1 and Postgres adapters come with deployment.
