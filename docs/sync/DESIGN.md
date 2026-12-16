# Codex Meter accounts and sync: design

Status: draft for Bennett, Dec 13 2026. Target: 3.1 (or 3.5); pulled into 3.0.x only if it is ready early.
Branch: `claude/project-thread-mk69fh` (long-lived feature branch off `alpha`; never merged into an alpha cut until Bennett says so).

## Goals

1. Sign in to a Codex Meter account (Clerk: Google, Apple, GitHub, email code) on Android, iPhone, Mac, Windows and Linux.
2. Every device reports **usage numbers only**. Provider tokens, cookies and API keys never leave the device that holds them.
3. One device per provider account is the **fetcher**. If it goes quiet, or loses the account, another device that holds the account takes over, and history stays continuous.
4. Every device sees every account's usage, even accounts it is not signed in to, and pull-to-refresh or a reset-credit request on one device is relayed to the fetcher.
5. A hosted **MCP server with OAuth**: agents read usage by default; using reset credits is off unless the user turns it on.
6. The server is a thin, fast proxy that runs on Cloudflare Workers, Vercel (Edge or Node), Deno, Bun or plain Node with no code changes.

## Non-goals

- No provider credential sync, ever. A device without the account cannot fetch; it can only ask a device that has it.
- No server-side scraping or provider API calls.
- No social or sharing features in this release.

## Architecture

```
 device A (holds Claude #1)  ──┐  HTTPS + E2E-sealed payloads    ┌── device B (holds Claude #1, Codex #1)
 device C (holds nothing)    ──┼──────►  sync server (shim)  ◄───┤
 agent via MCP (OAuth)       ──┘      storage adapter (KV/SQL)   └── device D ...
```

- **Server** (`server/`): TypeScript, built on the Web `fetch` standard (Request → Response) with Hono-style routing and zero Node APIs in the core. Entry adapters: `workers.ts`, `vercel.ts`, `node.ts`. Storage is behind one small `Store` interface with three adapters: Cloudflare D1, Postgres (Neon/Vercel Postgres/Supabase), and SQLite (self-host and tests). Live relay uses Durable Objects on Workers and falls back to short long-poll (25 s) everywhere else, so no platform-specific push is required. Optional FCM/APNs wakeups later.
- **Auth**: devices exchange the Clerk session JWT for a server **device token** once (`POST /v1/devices`). The server verifies Clerk JWTs against Clerk's JWKS (cached), so no Clerk secret is needed at request time. The device token is a random 256-bit bearer value stored hashed (SHA-256) server-side, revocable per device from Settings.
- **Clients**: one shared sync engine per stack, matching how the apps are already split: Kotlin (Android), Swift (`CodexMeterCore`, iPhone and Mac), and the desktop core (Windows/Linux). Each speaks the same JSON protocol from `server/protocol/` (JSON Schema, checked by tests on all three stacks).

## Data model

Everything is scoped to a Clerk user id (`user_…`), the only identity the server stores. No email, name or avatar is stored; the client gets those from Clerk directly.

| Table | Columns | Notes |
|---|---|---|
| `devices` | id, user_id, name_sealed, platform, token_hash, last_seen, created | name is E2E-sealed; platform is coarse (`android`, `ios`, `macos`, `windows`, `linux`) |
| `accounts` | id, user_id, provider, account_ref, label_sealed, fetcher_device_id, fetcher_since | `account_ref` = HMAC-SHA256(account key, user's sync key): stable, unlinkable, never the email |
| `holdings` | account_id, device_id, healthy, last_ok, last_error_kind | which devices hold which accounts, and whether their last fetch worked |
| `snapshots` | account_id, taken_at, device_id, body_sealed, meter_summary | latest per account plus a ring of history points |
| `history` | account_id, bucket_start, body_sealed | 5-minute buckets, deduped by (account, bucket); 90 days kept |
| `commands` | id, account_id, kind (`refresh`/`use_reset`), origin, state, created, expires | relayed requests; expire after 2 minutes |
| `mcp_grants` | id, user_id, client_id, scopes, created, last_used | OAuth grants, revocable |

## Privacy and end-to-end encryption

- **Sync key.** On first sign-in a device creates a random 256-bit sync key. Other devices get it by a short pairing step (QR code or 8-word code shown on a signed-in device, sealed with X25519 to the new device's key). The server never sees it. Lose every device → start fresh history (we say so plainly in the UI).
- **What is sealed** (AES-256-GCM with the sync key; native on Android, Apple, .NET and Web Crypto): device names, account labels ("Personal", "Work"), plan names, full snapshot bodies and history.
- **What the server can read**, because it needs it: provider kind (`claude`, `codex`, …), opaque `account_ref`, timestamps, device liveness, and a tiny `meter_summary` (percent used per window and next reset time). The summary exists only so the MCP server can answer without a device online; users can turn it off ("Agents read only while a device is online").
- **Never sent**: provider tokens, cookies, API keys, emails, org ids, raw provider responses.
- Transport is HTTPS only; HSTS; no third-party analytics. Logs carry request ids and status codes, never bodies.

## Fetcher election and failover

- Each account has one `fetcher_device_id`. Default pick: the device that most recently fetched it successfully, preferring always-on platforms (desktop > Android > iPhone, since iOS background time is scarce).
- The fetcher heartbeats with each upload (normal cadence, 5 min). Other holders keep fetching on their usual schedule **locally** but do not upload while a healthy fetcher exists, so provider rate limits are not doubled.
- **Takeover:** if the fetcher has not uploaded for 2× its cadence (10 min), or reports the account missing or signed out, the next holder that checks in gets `you_are_fetcher: true` and starts uploading. Lease is compare-and-set on `(account_id, fetcher_device_id)`, so two devices cannot both win.
- **Continuity:** history is bucketed by time, not by device; a takeover simply keeps filling buckets. On reconnect, any device uploads local history points for buckets the server lacks (gap fill), so an outage on the fetcher is backfilled by whoever was watching.
- A device that does not hold an account shows it from the server, marked with which device fetches it and when.

## Remote refresh and reset relay

- Pull-to-refresh on a device that lacks the account (or always, when "Refresh everywhere" is on) posts `commands{kind: refresh}`. The fetcher picks it up over its live channel (Durable Object WebSocket or long-poll), fetches, uploads, and the asker sees the new snapshot. Timeout 20 s → "Device X didn't answer".
- `use_reset` works the same, but the fetcher shows it in its own history log and refuses if the device has its own reset rules turned off. Every reset request records who asked (device or MCP client).

## MCP server

Endpoint `/mcp` (Streamable HTTP), OAuth 2.1 with PKCE and dynamic client registration, Clerk as the identity step.

| Scope | Default | Tools |
|---|---|---|
| `usage:read` | always on | `list_accounts`, `get_usage`, `get_history`, `get_resets` (counts and expiry) |
| `usage:refresh` | on (Bennett, Dec 13); switch off per agent | `refresh_usage` (rate-limited, 1/account/min) |
| `resets:use` | **off** | `use_reset_credit` |

- The consent screen lists each scope with a switch; `resets:use` starts off with a one-line warning.
- `use_reset_credit` is **always listed** so agents can discover it, but without the scope it returns an MCP tool error: "Using reset credits is turned off for this connection. The account owner can turn it on in Codex Meter → Settings → Connected agents." It never queues a command.
- Settings → Connected agents lists each grant with its scopes as toggles and a Disconnect button, so scopes can change after consent without reconnecting.
- Labels and plan names are decrypted only on devices, so MCP sees accounts as `Claude Code (account 1)` unless the user opts in to share labels with agents (a device then uploads a label copy sealed for the server).

## API sketch (v1)

```
POST /v1/devices                 Clerk JWT → device token
GET  /v1/state?since=cursor      accounts, fetcher assignments, snapshots, pending commands
PUT  /v1/accounts/:ref/snapshot  upload (fetcher only; others get 409 + current fetcher)
POST /v1/accounts/:ref/history   gap-fill batch
POST /v1/accounts/:ref/commands  refresh | use_reset
GET  /v1/live                    WebSocket or long-poll for commands and fresh snapshots
DELETE /v1/devices/:id           sign out a device
/mcp, /oauth/*                   MCP and OAuth
```

## Stages

1. **Server core** (this branch first): protocol schemas, `Store` with SQLite + D1 adapters, device auth, snapshots, election, commands, long-poll, full tests. Runs locally and on Workers via `wrangler dev`.
2. **Android client**: Clerk sign-in, pairing, sync engine, "Synced from Pixel" labels, remote refresh. Settings → Account page (previews to Bennett first: this is UI).
3. **Apple client** (iPhone + Mac), then **Windows/Linux**.
4. **MCP + OAuth** with consent screen and Connected agents settings.
5. Hardening: rate limits, abuse limits per user, load test, deploy guides for Workers and Vercel.

## Needs from Bennett

- Clerk app (publishable key + instance domain) when stage 2 starts.
- Where to deploy first (Cloudflare Workers recommended: D1 + Durable Objects fit the live relay) and a domain.

