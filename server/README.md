# Codex Meter sync server

The thin sync service from [docs/sync/DESIGN.md](../docs/sync/DESIGN.md): devices upload sealed usage snapshots, the server picks one fetcher per account and hands over when it goes quiet, relays refresh and reset requests, and serves an MCP endpoint with OAuth.

No dependencies. Node 22.18+ runs the TypeScript directly.

```
cd server
npm test                                   # node:test suite
SYNC_DEV_AUTH=1 npm start                  # local server on :8787, "dev:user_x" sign-in
CLERK_ISSUER=https://clerk.example SYNC_SECRET=... npm start
```

The core is one `fetch(Request) => Response` handler (`src/app.ts`). Hosts: `src/node.ts`, `src/workers.ts` (Cloudflare), `src/vercel.ts`. Node and Vercel use in-memory storage. The Worker requires D1.

## Cloudflare setup

1. In this directory copy `wrangler.example.toml` to the ignored `wrangler.toml`. Choose an unused hostname in the target zone. Set the custom domain and its matching HTTPS origin without a trailing slash.
2. Configure Clerk for this origin and Google sign-in. Enter its issuer and publishable key in the local config. The Worker has no development login.
3. Create the database with `wrangler d1 create codex-meter-connect`, fill in its ID and apply `wrangler d1 migrations apply codex-meter-connect --remote`.
4. Supply a separate random signing secret of at least 32 bytes via `wrangler secret put SYNC_SECRET`. Keep it stable across deployments. Never supply a provider token.
5. Run `wrangler deploy`. Verify that `/healthz` returns 200, that OAuth discovery advertises the configured host and that anonymous POSTs to `/mcp` return 401. Then verify device enrollment, consent, usage and revocation with a test account.

The daily trigger removes expired authorization codes and grants, old commands and history older than 90 days. CI runs the migration against SQLite and exercises independent handlers sharing one database. A separate Miniflare test runs the Worker against an emulated D1 binding. Live Clerk and hosted D1 verification is separate.

## Android enrollment preview

Build the Android app with `-PCONNECT_ORIGIN=https://meter.example.com`, substituting the Worker's exact public origin. An empty property keeps the existing prototype. Use the Glass or Expressive account screen. No provider sign-in is required for this check.

1. Start sign-in on the phone and confirm the account in the browser. Clerk must allow the Worker origin. The fixed Android callback carries a one-time code and state. The app keeps the verifier and the resulting device token encrypted using Android Keystore.
2. Open Connected agents and copy the MCP address. Authorize a test client, return to the app and check the granted permissions. This preview manages access only. It sends no usage data and executes no remote commands.
3. Disconnect the client and verify its next MCP request receives HTTP 401. Sign out on the phone and check that the device disappears. On network failure the previous state stays visible so the operation can be retried.
