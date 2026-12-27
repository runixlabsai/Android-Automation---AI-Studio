# Google Play Console Declarations (`v1.5.0-ai-studio`)

Use these pre-filled, code-verified answers when completing the **App content** section in Google Play Console for `com.aistudio.commandcenter.rnxlab`.

---

## 1. Privacy Policy
- Host `/public/privacy-policy.html` on an HTTPS URL (e.g., GitHub Pages, Firebase Hosting, or your domain) and paste that URL into **App content → Privacy policy**.
- Source Markdown: `/docs/PRIVACY_POLICY.md`.

## 2. App Access (Reviewer Instructions)
- Selection: **All or some functionality is restricted** (optional Google Sign-In for cloud sync & Gemini AI Ops).
- Reviewer instruction to paste:
  > Sign-in is optional. Tap **"Continue Offline (Local Tools Only)"** on the launch screen to access the full Command Center (Status, Actions, Jobs, Files, Server Settings, Connection Doctor, Offline Vault cache views, and Recovery Kit tools) with zero credentials required. Live remote execution requires the user's own private Tailscale/MagicDNS server; without one, the app runs safely in Preview mode with simulated status data.

## 3. Ads
- Does your app contain ads? **No** (zero ad SDKs declared or bundled).

## 4. Content Rating (IARC)
- Category: **Utility, Productivity, Communication, or Other**.
- Violence, sexuality, profanity, drugs, gambling, user-to-user public chat, location sharing, digital purchases: **No**.
- Expected rating: **Everyone / PEGI 3**.

## 5. Target Audience & Content
- Target age group: **18 and over** (Creator Program & enterprise/developer operator audience).
- Appealing to children: **No**.

## 6. Advertising ID
- Does your app use Advertising ID? **No**.

## 7. Data Safety Form (Copy-Paste Matrix)

### Overview
- Does your app collect or share any of the required user data types? **Yes** (only when the user opts into Google Sign-In or AI features).
- Is all of the user data collected by your app encrypted in transit? **Yes** (`usesCleartextTraffic="false"`, HTTPS/TLS enforced).
- Do you provide a way for users to request that their data is deleted? **Yes** (in-app deletion + email deletion request via `dragynovaeigis@gmail.com`).

### Data Types

| Category | Data Type | Collected | Shared | Ephemeral | Optional / Required | Purpose |
|---|---|---|---|---|---|---|
| **Personal info** | Name (Google Sign-In display name) | Yes | No | No | Optional (only if signing in) | App functionality, Account management |
| **Personal info** | Email address | Yes | No | No | Optional (only if signing in) | App functionality, Account management |
| **Personal info** | User IDs (`uid`) | Yes | No | No | Optional (only if signing in) | App functionality, Account management, Fraud prevention / Security (App Check) |
| **App activity** | In-app messages / user-generated content (OmniChat, Vault notes, Agents, Graph synced to `/users/{uid}`) | Yes | No | No | Optional (only if signing in & syncing) | App functionality |
| **Audio** | Voice or sound recordings (`RECORD_AUDIO`) | No (handled on-device by Android SpeechRecognizer / ephemeral prompt) | No | Yes | Optional | App functionality |
| **Device or other IDs** | App Check integrity tokens | Yes | No | Yes | Optional (release integrity) | Fraud prevention, security, and compliance |

### Explicitly NOT Collected
- Location (precise or approximate) — `BLUETOOTH_SCAN` uses `neverForLocation`.
- Contacts, Calendar, Photos/Videos, Files on shared storage, Health/Fitness, Financial info, Call logs, SMS.
- Analytics / Advertising ID / Crash reporting SDKs (none bundled).

## 8. App Category & Contact Details
- Application type: **App**
- Category: **Tools** (or **Productivity**)
- Contact email: `dragynovaeigis@gmail.com`
