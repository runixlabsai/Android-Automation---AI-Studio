# Android Automation (`v1.5.0-ai-studio`)

Native **Kotlin & Jetpack Compose** Command Center & OmniChat AI Ops Hub (`com.aistudio.commandcenter.rnxlab`, `versionCode = 4`), designed to pair securely with your private Tailscale / MagicDNS / loopback Server Commander backend and optional Firebase cloud sync.

## Key Capabilities

- **Command Center:** `Status`, `Actions`, `Jobs`, `Files`, `OmniChat`, and `Vault` with adaptive `NavigationBar` (phone) / `NavigationRail` (tablet), predictive back (`enableOnBackInvokedCallback="true"`), search filters, expandable detail cards, and Home Screen status widget + Quick Settings tile.
- **Zero-Trust Transport:** Enforces Tailscale IPv4 (`100.64.0.0/10`), MagicDNS (`*.ts.net` over HTTPS), or loopback (`127.0.0.1` / `localhost`) hosts; supports SPKI SHA-256 pinning, custom CA PEM, and Android KeyChain mTLS client certificates.
- **Connection Doctor & Fleet Sweeps:** Step-by-step `POLICY → DNS → TCP → TLS` diagnostics, X.509 expiry warnings, one-tap SPKI pin extraction, and parallel fleet-wide health sweeps.
- **AI Ops, Vault & Audit Integrity:** Optional Google Sign-In via Credential Manager (`Continue Offline (Local Tools Only)` works without login), Gemini AI Ops triage, encrypted offline read-only Vault cache, encrypted incremental vector RAG index, PBKDF2-AES-256-GCM backup recovery kits, and ECDSA-signed daily Merkle audit checkpoints.
- **Security & Privacy:** `allowBackup="false"`, `usesCleartextTraffic="false"`, zero third-party ad SDKs, zero broad storage or location permissions, `BLUETOOTH_SCAN` marked `neverForLocation`, and WorkManager R8 keep rules for `BackupAutomationWorker`, `GovernanceMonitorWorker`, and `VectorIndexSyncWorker`.

## Publishing & Release Readiness

- **Pre-publish audit:** `./scripts/verify_play_readiness.sh`
- **Local upload keystore & GitHub Secrets helper:** `./scripts/setup_play_signing_secrets.sh`
- **CI & Play Internal Testing pipeline:** `.github/workflows/android-ci.yml` (includes debug-signature rejection gate before Play upload)
- **Guides & Play Console declarations:**
  - `docs/RELEASE_AND_PLAY_SIGNING.md`
  - `docs/PLAY_STORE_LISTING_AND_QA.md`
  - `docs/DATA_SAFETY_FORM.md`
  - `docs/PRIVACY_POLICY.md` & hostable `public/privacy-policy.html`
  - `docs/store-assets/play-store-icon-512.png` (`512×512`) & `docs/store-assets/feature-graphic-1024x500.png` (`1024×500`)

## Verification Commands

```bash
./scripts/verify_play_readiness.sh
./gradlew :app:testDebugUnitTest --console=plain
./gradlew :app:assembleRelease --console=plain
```
