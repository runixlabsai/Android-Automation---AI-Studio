# Play Store Listing & Live-Device QA Matrix (`v1.5.0-ai-studio`)

## 1. Google Play Store Metadata (Policy-Compliant)
- **App title (≤ 30 chars):** `Android Automation` (18 chars)
- **Short description (≤ 80 chars):** `Command Center for Tailscale hosts, AI Ops, encrypted vaults & signed playbooks.`
- **Full description highlights:**
  - Connect securely to your own Tailscale IPv4 (`100.64.0.0/10`), MagicDNS (`*.ts.net` over HTTPS), or loopback hosts with optional SPKI pinning, custom CA PEM, and Android KeyChain mTLS client certificates.
  - Monitor fleet health with quorum probes, fleet-wide Connection Doctor sweeps, TLS certificate rotation warnings, and a Home Screen status widget.
  - Run approval-gated playbooks, verify ECDSA-signed daily Merkle audit checkpoints, and inspect an encrypted offline read-only Vault cache when disconnected.
  - Generate and restore PBKDF2-AES-256-GCM multi-device backup recovery kits with human-readable verification checksums.
  - Optional Google Sign-In enables cloud sync and Gemini AI Ops tooling; Local Offline Mode works without sign-in.

## 2. Store Assets & Required URLs
- [ ] **Privacy Policy URL** — Host `/public/privacy-policy.html` over HTTPS (source: `/docs/PRIVACY_POLICY.md`).
- [x] **App Icon (512×512 PNG)** — Exported to `/docs/store-assets/play-store-icon-512.png` from the custom adaptive launcher icon.
- [x] **Feature Graphic (1024×500 PNG)** — Generated to `/docs/store-assets/feature-graphic-1024x500.png` matching the `#05070B` dark console aesthetic.
- [ ] **Phone & Tablet Screenshots (min 2 each):** Status Console, Interactive Knowledge Graph (full-screen), Server Settings + Connection Doctor TLS panel, and Evolution Ops (Fleet Doctor + Key Escrow).
- [ ] **Data Safety Form:** Drafted & ready to copy from `/docs/DATA_SAFETY_FORM.md` (optional Google Sign-In, local-only encrypted logs/cache, encrypted-in-transit, reviewer offline instructions).
- [x] **Automated Pre-Publish Audit:** Run `./scripts/verify_play_readiness.sh`.

## 3. Physical-Device QA Matrix (Pre-Production)
Automated unit/Robolectric/Compose checks (**114/114 passed**) verify business logic and UI flows, **but cannot test real Tailscale VPN tunnels, NFC hardware, hardware biometrics, KeyChain `.p12` prompts, or Android 14+ swipe gestures**. Run the manual checks below on a real Android 12–16 device before promoting from Internal Testing:

| Flow | Automated (Cloud) | Physical-Device Verification Step | Pass Criteria | Manual Sign-Off |
|---|---|---|---|---|
| **Tailscale & MagicDNS** | ✅ Logic & UI (`PlatformHardeningAndFlowTest`) | Enter `node.tailnet.ts.net` in Server Settings and run Connection Doctor | HTTPS enforced automatically; DNS/TCP/TLS steps show latency & cert expiry days | `[ ]` |
| **SPKI Pinning & Rotation** | ✅ Pin math & rotation logic (`ProductionReadinessEnhancementsTest`, `NextGenPlatformUpgradesTest`) | Tap **Use as SPKI Pin** on Doctor panel, reconnect, then test with wrong pin | Matching pin connects; mismatched pin blocks connection & alerts `SPKI pin mismatch` | `[ ]` |
| **mTLS Client Cert** | ✅ Alias persistence & SSL builder (`NextGenPlatformUpgradesTest`) | Import a `.p12` cert into Android settings → select alias in TLS section | Proxy accepts client cert handshake; **Clear** detaches alias cleanly | `[ ]` |
| **Biometrics & Auth** | ✅ Timeout & local fallback | Cold launch offline & online | Auto sign-in times out after 4.5s cleanly; Biometric prompt gates token actions | `[ ]` |
| **NFC / BT Audit** | ✅ Shortcut directive routing (`PlatformHardeningAndFlowTest`) | Tap an NDEF tag and launch **BT/BLE Audit** launcher shortcut | Shortcut routes straight to Vault I/O; NFC event records in activity log | `[ ]` |
| **Recovery Kit Escrow** | ✅ Encrypt/checksum/import UI (`ProductionReadinessEnhancementsTest`, `NextGenPlatformUpgradesTest`) | Create kit → share JSON → re-import via **Import Kit** → apply | Checksum verifies (`XXXX-XXXX`); wrong passphrase rejected; secret applied to backups | `[ ]` |
| **Offline Vault & Widget** | ✅ Cache encryption, inline views & widget colors (`NextGenPlatformUpgradesTest`) | Sign out / disable network → open Vault Notes & Graph; check widget | Cached notes/nodes appear with `READ-ONLY` badge; widget reflects cert/quorum color | `[ ]` |
| **Predictive Back** | ✅ Manifest flag enabled | Swipe back from secondary tabs on Android 14+ | Smooth predictive back animation returns to Status tab without flicker | `[ ]` |
