# Release Signing & Google Play App Signing Guide

This guide prepares **Android Automation** (`com.aistudio.commandcenter.rnxlab`, `v1.5.0-ai-studio`, `versionCode = 4`) for production distribution via **Google Play App Signing** and **Play Internal Testing**.

> **Why AI Studio Publishing Shows `403 Forbidden: APK has been signed in debug mode`:**  
> In AI Studio preview builds, `app/build.gradle.kts` signs APKs/bundles with `debugConfig` (`debug.keystore`). Google Play rejects debug-signed uploads. Use `./scripts/setup_play_signing_secrets.sh` and `.github/workflows/android-ci.yml` (which injects your real upload keystore via `-Pandroid.injected.signing.*` and verifies the AAB is **not** signed with `CN=Android Debug`) to upload a production-signed AAB to Play Console.

> **Security Rule:** Never commit `.jks` / `.keystore` files, `keystore.properties`, or Play service-account JSON keys to Git. Store all signing secrets in your CI/CD secret vault (GitHub Actions Secrets) or password manager.

---

## 1. Generate a Dedicated Upload Keystore (Offline / Local Machine)

Run this once on a trusted workstation (do **not** reuse `debug.keystore`):

```bash
keytool -genkeypair -v \
  -keystore android-automation-upload.jks \
  -storetype PKCS12 \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000 \
  -alias upload
```

Store a backup of `android-automation-upload.jks` and its passwords in at least two offline/encrypted locations.

---

## 2. Enable Google Play App Signing

1. Open **Google Play Console** → your app → **Test and release** → **App integrity** → **App signing**.
2. Opt in to **Play App Signing** (Google manages the final distribution key; you keep the upload key).
3. Record the **App signing key certificate** `SHA-1` and `SHA-256` fingerprints.
4. Record the **Upload key certificate** `SHA-1` and `SHA-256` fingerprints.

---

## 3. Register Production Fingerprints in Firebase

Because this app uses Firebase Auth (Google Sign-In via Credential Manager) and App Check:

1. Open **Firebase Console** → **Project Settings** → **Your apps** (`com.aistudio.commandcenter.rnxlab`).
2. Add **both** the Play App Signing `SHA-1`/`SHA-256` and Upload key `SHA-1`/`SHA-256` fingerprints.
3. Re-download `google-services.json` and update your release environment securely.
4. Verify App Check (Play Integrity provider) is active for the release package name.

---

## 4. Configure Release Signing via CI Secrets / Environment

Use `keystore.properties.example` as a template for local/CI release builds without hardcoding credentials in Gradle:

| GitHub Secret Name | Purpose |
|---|---|
| `ANDROID_UPLOAD_KEYSTORE_B64` | Base64-encoded `android-automation-upload.jks` |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | Upload key alias (`upload`) |
| `ANDROID_KEY_PASSWORD` | Upload key password |
| `PLAY_SERVICE_ACCOUNT_JSON` | Google Play Console API JSON (Internal Testing upload only) |

---

## 5. Pre-Submission Compliance Checklist

- [ ] `versionCode` incremented above the previous Play Store upload (currently `4`)
- [ ] `versionName` matches the release tag (`v1.5.0-ai-studio`)
- [ ] `./scripts/verify_play_readiness.sh` passes all checks
- [ ] `./gradlew :app:testDebugUnitTest --console=plain` passes 100%
- [ ] `./gradlew :app:assembleRelease --console=plain` passes R8 & `lintVitalRelease`
- [ ] Data Safety form submitted using `/docs/DATA_SAFETY_FORM.md`:
  - Google Sign-In account identity (optional; local offline mode works without sign-in)
  - Encrypted local-only vector index, Vault cache, and audit logs (stay on device)
  - Network traffic restricted to user-configured Tailscale/MagicDNS/loopback hosts
- [ ] Hosted HTTPS Privacy Policy URL published from `/public/privacy-policy.html`
- [ ] No broad storage permissions (`READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE`) declared
- [ ] No third-party ad SDKs or dynamic code loading
- [ ] Custom adaptive launcher icon verified on light/dark home screens
