# Privacy Policy — Android Automation

**Effective date:** December 27, 2026  
**App name:** Android Automation  
**Package name:** `com.aistudio.commandcenter.rnxlab`  
**Current version:** `1.5.0-ai-studio`  
**Developer contact:** `dragynovaeigis@gmail.com`

---

## 1. Overview

**Android Automation** is a personal Command Center and AI Ops companion designed to connect exclusively to your own user-configured Tailscale (`100.64.0.0/10`), MagicDNS (`*.ts.net` over HTTPS), or loopback (`127.0.0.1` / `localhost`) hosts. We do not sell personal data, do not display advertisements, and do not include third-party advertising or cross-app tracking SDKs.

---

## 2. Information We Process & Where It Lives

### A. Optional Google Sign-In & Cloud Sync (Firebase)
- Signing in with Google via Android Credential Manager is **optional**. You can choose **Continue Offline (Local Tools Only)** at any time.
- If you sign in, your account identifier (`uid`), display name, and email address are processed by **Firebase Authentication** solely to authenticate your session.
- Cloud-synced records you explicitly create (OmniChat messages, Notes Vault entries, Agent definitions, Knowledge Graph nodes/edges, and extractions) are stored in **Firebase Firestore** under your private `/users/{userId}` path, protected by per-user access control rules.
- **Firebase App Check** (reCAPTCHA Enterprise in release builds) verifies app integrity to protect backend endpoints from abuse.

### B. AI Features (Optional)
- When you actively submit a prompt or governance triage request in Gemini AI Ops / OmniChat, only the text context you choose to send is transmitted over HTTPS to **Firebase AI Logic** (Google Gemini API) to generate your response.
- If you configure an optional third-party AI provider key, it is stored locally on your device encrypted with Android Keystore and sent directly to your selected provider when you invoke it.

### C. User-Configured Remote Hosts (Tailscale / MagicDNS / mTLS)
- Connections to your self-hosted Server Commander or MCP servers use the host address, ports, optional bearer/approval tokens, SPKI pins, custom CA certificate, and Android KeyChain mTLS client certificate alias you enter.
- These settings remain on your device inside Android Keystore-protected encrypted storage and are excluded from automatic Android cloud backups (`allowBackup="false"`).
- We never receive, store, or inspect traffic sent between your device and your private Tailscale/MagicDNS servers.

### D. Device-Local Encrypted Storage
- Offline Vault read-only snapshots, encrypted vector search indices, backup recovery kit settings, and signed daily Merkle audit checkpoints stay **exclusively on your device** in encrypted storage.
- Automatic Android cloud backup and device-to-device transfer are explicitly disabled via `data_extraction_rules.xml` and `backup_rules.xml`.

---

## 3. Permissions Used

| Permission | Purpose | When Requested |
|---|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | Connect to user-configured Tailscale/MagicDNS/loopback hosts and optional Firebase services | Install-time (normal) |
| `USE_BIOMETRIC` | Optional biometric prompt before signing approvals or unlocking protected tokens | Install-time (hardware-gated) |
| `NFC` | Optional reading of `androidautomation://` / `server-commander://` NDEF tags | Install-time (hardware-optional) |
| `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN` (`neverForLocation`) | Optional Bluetooth device audit and automation triggers (never used to derive location) | Runtime prompt only when used |
| `POST_NOTIFICATIONS` | Optional alerts for pending approvals, cert expiry, and pin mismatches | Runtime prompt only when enabled |
| `RECORD_AUDIO` | Optional voice input inside OmniChat / Jobs using Android speech recognition | Runtime prompt only when tapping mic |

- **No broad storage permissions** (`READ_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`) are requested. File import/export uses the zero-permission Android Storage Access Framework (`OpenDocument`).
- **No location permissions** are requested.

---

## 4. Data Sharing & Third Parties

We do **not** sell, rent, or share personal data with data brokers or advertisers. Data is processed only by:
- **Google Firebase** (Authentication, Firestore, App Check, Firebase AI Logic) when you use optional sign-in or AI features.
- **Your own configured hosts** (Tailscale/MagicDNS/loopback endpoints and any optional custom AI endpoint you explicitly enter).

---

## 5. Data Retention, Security & Deletion

- All network requests outside local loopback require **HTTPS/TLS** (`usesCleartextTraffic="false"`), with optional SPKI pinning, custom CA PEM, and mTLS KeyChain certificates.
- Local secrets and caches are encrypted using the Android Keystore and cleared when you uninstall the app or clear app storage.
- To delete cloud-synced data under `/users/{userId}`, delete items inside the app or send a deletion request to **`dragynovaeigis@gmail.com`** from the Google Account email associated with your sign-in. Verified deletion requests are processed within 30 days.

---

## 6. Children's Privacy

Android Automation is intended for adult technical operators (**18+**) and is not directed to children under 13. We do not knowingly collect personal information from children.

---

## 7. Changes to This Policy

We may update this Privacy Policy when new features are introduced. Material changes will update the **Effective date** at the top of this page and inside the release notes.

---

## 8. Contact

Questions or privacy/data-deletion requests: **`dragynovaeigis@gmail.com`**
