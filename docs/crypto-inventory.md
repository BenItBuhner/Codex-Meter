# Crypto inventory

One row per place this repo uses cryptography (repo-hardening phase 1, Dec 2026). Key locations give
secret **names** or file paths only, never values. Owner is the maintainer (Bennett) for every row.

| System / file | Purpose | Algorithm(s) today | Key location (path or secret NAME only) | Lifetime / rotation | PQ-ready? / swap plan | Owner |
|---|---|---|---|---|---|---|
| Android release keystore (`android/ci/release-keystore.p12.enc`, `build-apk.yml` tag job) | APK + Wear APK signing | RSA-3072 / SHA-256 (APK Signature Scheme v2+), PKCS12 | encrypted file in repo; unlocked by secret `ANDROID_SIGNING_PASSWORD` (Environment `release`) | key never expires (validity 10000 days); rotation = new app identity, record only | blocked on Android platform PQ signing support; record only | Bennett |
| Keystore-at-rest wrapper (`build-apk.yml` "Configure release signing") | protect the keystore blob in git | AES-256-CBC, PBKDF2 600k iterations; integrity HMAC-SHA256 (`.p12.enc.hmac`) keyed from SHA-256 of the password | secret `ANDROID_SIGNING_PASSWORD` | rotates with the password (re-encrypt + new HMAC) | symmetric, 256-bit: PQ-adequate; could move to AES-GCM, ticket below | Bennett |
| Local/dev APK signing (`android/build.sh`, CI perf-budget job) | throwaway debug/PR signing | RSA-3072 / RSA-2048 generated per run | generated on the runner, never stored | per run | n/a (not trusted by anyone) | Bennett |
| Release checksums (`SHA256SUMS*.txt`, `ReleaseIntegrity.java`, desktop update installers) | in-app update download integrity | SHA-256 | published with each GitHub release | per release | hash only, PQ-adequate; no signature over the checksum file yet (ticket below) | Bennett |
| Windows installer Authenticode check (`WindowsUpdateInstaller.cs`) | reject installers with an invalid signature | Authenticode (RSA / SHA-256, OS-provided) | OS trust store; installers are currently unsigned | n/a | depends on Windows platform PQ support | Bennett |
| macOS app (`macos-ci.yml`) | `codesign --verify` of an ad-hoc signed build | ad-hoc code signature (SHA-256) | none (no Developer ID certificate in CI) | n/a | n/a | Bennett |
| Android token store (`SecureTokenStore.java`) | encrypt provider OAuth tokens at rest | AES-256-GCM, key in AndroidKeyStore | device AndroidKeyStore, per install | per install | symmetric, PQ-adequate | Bennett |
| iOS / macOS token store (`KeychainTokenStore.swift`) | provider tokens at rest | Keychain (OS-managed) | device Keychain | per install | OS-managed | Bennett |
| Windows token store (`Platform.cs`) | provider tokens at rest | DPAPI (CurrentUser) | Windows user profile | per user | OS-managed | Bennett |
| Linux token store (`AesKeyProtector`, `Platform.cs`) | provider tokens at rest | AES-256-GCM; key in Secret Service keyring, else a 0600 file | login keyring / `~/.local/share/codex-meter` | per install | symmetric, PQ-adequate | Bennett |
| OAuth sign-in (PKCE) (`Pkce.java`, `ProviderClients.*`, `ClaudeCodeOAuth.swift`, `GrokBuildApi.java`, `DeviceAuth.java`) | authorization-code flows to providers | PKCE S256 (SHA-256), random state | no stored key; Antigravity client from secrets `ANTIGRAVITY_CLIENT_ID` / `ANTIGRAVITY_CLIENT_SECRET` (Environment `release`, release builds only) | per sign-in; OAuth client is the provider's public desktop client | algorithm fixed by each provider's OAuth spec | Bennett |
| Account / tile ids (`SignInAccount.java`, `ProviderAccountSlots.swift`, Wear tiles) | non-secret stable ids | SHA-256 (truncated) | none | n/a | not security-relevant | Bennett |
| TLS to provider usage APIs (Android `HttpURLConnection`, Apple `URLSession`, .NET `HttpClient`) | transport to provider and GitHub endpoints | TLS 1.2/1.3, platform-negotiated curves | platform trust stores; no certificate pinning | n/a | no TLS version or curve pinning anywhere, so hybrid X25519MLKEM768 arrives with OS/runtime updates | Bennett |
| GitHub Actions `GITHUB_TOKEN` | CI API access | GitHub-issued token | per-run, read-only by default (`permissions: contents: read`) | per run | GitHub-managed | Bennett |

Swappability checklist:
- [ ] Every algorithm choice (JWT alg, HMAC hash, signing scheme) is a config value read through one module, not a literal scattered in code. *Ticketed:* the app has no JWT/HMAC signing of its own; the only literals are SHA-256 (PKCE S256, fixed by the OAuth spec; checksums) and AES-GCM in the per-platform token stores. Centralizing those is part of the validated-config follow-up (hardening item 8).
- [x] TLS clients don't pin TLS 1.2 or specific curves; platform defaults are used everywhere (no `SslProtocols`, `minTlsVersion`, `CertificatePinner` or custom trust managers in the code).
- [ ] SSH deploy keys are ed25519; servers run OpenSSH >= 10. *n/a:* this repo uses no SSH deploy keys; CI uses `GITHUB_TOKEN` only.
- [ ] *Ticketed:* sign `SHA256SUMS*.txt` (e.g. minisign/Sigstore) so in-app updates verify a signature, not just a hash from the same release.
- [ ] *Ticketed:* move the keystore wrapper from AES-256-CBC + HMAC to an AEAD (AES-256-GCM) next time the password rotates.
