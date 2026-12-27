#!/usr/bin/env bash
# Pre-publish Play Store readiness audit for Android Automation.
# Checks version sync, R8 worker keep rules, Play Creator Program policy compliance,
# secret hygiene, and store asset dimensions.
set -euo pipefail

PASS=0
FAIL=0

ok()   { echo "  [PASS] $1"; PASS=$((PASS + 1)); }
fail() { echo "  [FAIL] $1"; FAIL=$((FAIL + 1)); }

echo "==> 1. Version & Metadata Sync"
GRADLE_VERSION=$(grep -E 'versionName\s*=' app/build.gradle.kts | head -n1 | sed -E 's/.*"([^"]+)".*/\1/')
GRADLE_CODE=$(grep -E 'versionCode\s*=' app/build.gradle.kts | head -n1 | tr -dc '0-9')
APP_ID=$(grep -E 'applicationId\s*=' app/build.gradle.kts | head -n1 | sed -E 's/.*"([^"]+)".*/\1/')
APP_NAME=$(grep -E 'name="app_name"' app/src/main/res/values/strings.xml | sed -E 's/.*>([^<]+)<.*/\1/')
META_NAME=$(grep -E '"name"' metadata.json | head -n1 | sed -E 's/.*"name"[[:space:]]*:[[:space:]]*"([^"]+)".*/\1/')

echo "      applicationId=${APP_ID}, versionCode=${GRADLE_CODE}, versionName=${GRADLE_VERSION}"
if [[ "${#APP_NAME}" -le 30 ]]; then ok "App title <= 30 chars ('${APP_NAME}', ${#APP_NAME} chars)"; else fail "App title exceeds 30 chars"; fi
if [[ "${APP_NAME}" == "${META_NAME}" ]]; then ok "metadata.json name matches strings.xml app_name"; else fail "metadata.json name ('${META_NAME}') != app_name ('${APP_NAME}')"; fi
if grep -q "${GRADLE_VERSION}" app/src/main/res/values/strings.xml; then ok "strings.xml matches versionName (${GRADLE_VERSION})"; else fail "strings.xml missing ${GRADLE_VERSION}"; fi
if grep -q "${GRADLE_VERSION}" metadata.json; then ok "metadata.json matches versionName (${GRADLE_VERSION})"; else fail "metadata.json missing ${GRADLE_VERSION}"; fi
if grep -q "${GRADLE_VERSION}" docs/RELEASE_AND_PLAY_SIGNING.md; then ok "RELEASE_AND_PLAY_SIGNING.md matches versionName (${GRADLE_VERSION})"; else fail "RELEASE_AND_PLAY_SIGNING.md missing ${GRADLE_VERSION}"; fi
if grep -q "${GRADLE_VERSION}" docs/PLAY_STORE_LISTING_AND_QA.md; then ok "PLAY_STORE_LISTING_AND_QA.md matches versionName (${GRADLE_VERSION})"; else fail "PLAY_STORE_LISTING_AND_QA.md missing ${GRADLE_VERSION}"; fi

echo "==> 2. ProGuard / R8 Worker Keep Rules"
for WORKER in BackupAutomationWorker GovernanceMonitorWorker VectorIndexSyncWorker; do
  if grep -q "com.example.domain.${WORKER}" app/proguard-rules.pro; then
    ok "ProGuard keeps ${WORKER}"
  else
    fail "ProGuard missing keep rule for ${WORKER}"
  fi
done

echo "==> 3. Play Policy & Creator Program Compliance"
BANNED_PERMS="BIND_ACCESSIBILITY_SERVICE|REQUEST_INSTALL_PACKAGES|BIND_NOTIFICATION_LISTENER_SERVICE|READ_CALL_LOG|WRITE_CALL_LOG|PROCESS_OUTGOING_CALLS|READ_SMS|SEND_SMS|WRITE_SMS|RECEIVE_SMS|RECEIVE_WAP_PUSH|RECEIVE_MMS|READ_EXTERNAL_STORAGE|READ_MEDIA_IMAGES|READ_MEDIA_VIDEO|MANAGE_EXTERNAL_STORAGE|QUERY_ALL_PACKAGES|ACCESS_BACKGROUND_LOCATION|SYSTEM_ALERT_WINDOW"
if grep -qE "${BANNED_PERMS}" app/src/main/AndroidManifest.xml; then
  fail "Prohibited or broad permission found in AndroidManifest.xml"
else
  ok "Zero prohibited/broad permissions in AndroidManifest.xml"
fi
if grep -q 'usesPermissionFlags="neverForLocation"' app/src/main/AndroidManifest.xml; then
  ok "BLUETOOTH_SCAN declares neverForLocation"
else
  fail "BLUETOOTH_SCAN missing neverForLocation"
fi
if grep -q 'android:allowBackup="false"' app/src/main/AndroidManifest.xml; then
  ok "android:allowBackup=false set"
else
  fail "android:allowBackup=false missing"
fi
if grep -q 'android:usesCleartextTraffic="false"' app/src/main/AndroidManifest.xml; then
  ok "android:usesCleartextTraffic=false set"
else
  fail "android:usesCleartextTraffic=false missing"
fi
if grep -qiE "admob|play-services-ads|gms\.ads" app/build.gradle.kts gradle/libs.versions.toml; then
  fail "Ad SDK dependency detected"
else
  ok "Zero third-party ad SDKs"
fi
if grep -qE "DexClassLoader|PathClassLoader|System\.load\(" app/src/main/java/ -r; then
  fail "Dynamic code loading detected"
else
  ok "Zero dynamic code loading calls"
fi

echo "==> 4. Signing Hygiene & Play Release Blockers"
if grep -qE '^\*\.jks$' .gitignore && grep -qE '^keystore\.properties$' .gitignore; then
  ok ".gitignore excludes *.jks and keystore.properties"
else
  fail ".gitignore missing keystore secret exclusions"
fi
if find . -maxdepth 3 -name "*.jks" -o -name "keystore.properties" -o -name "play-service-account*.json" | grep -q .; then
  fail "Production signing secret file found inside repository!"
else
  ok "No production keystores or service account JSON committed"
fi

echo "==> 5. Store Listing Assets & Policy Documents"
for DOC in docs/PRIVACY_POLICY.md public/privacy-policy.html docs/DATA_SAFETY_FORM.md docs/PLAY_STORE_LISTING_AND_QA.md docs/RELEASE_AND_PLAY_SIGNING.md; do
  if [[ -s "${DOC}" ]]; then ok "Present: ${DOC}"; else fail "Missing or empty: ${DOC}"; fi
done
if [[ -s docs/store-assets/play-store-icon-512.png ]]; then
  ICON_DIM=$(identify -format "%wx%h" docs/store-assets/play-store-icon-512.png 2>/dev/null || echo "unknown")
  if [[ "${ICON_DIM}" == "512x512" ]]; then ok "Play icon verified (${ICON_DIM})"; else fail "Play icon dimensions mismatch: ${ICON_DIM}"; fi
else
  fail "Missing docs/store-assets/play-store-icon-512.png"
fi
if [[ -s docs/store-assets/feature-graphic-1024x500.png ]]; then
  FG_DIM=$(identify -format "%wx%h" docs/store-assets/feature-graphic-1024x500.png 2>/dev/null || echo "unknown")
  if [[ "${FG_DIM}" == "1024x500" ]]; then ok "Feature graphic verified (${FG_DIM})"; else fail "Feature graphic dimensions mismatch: ${FG_DIM}"; fi
else
  fail "Missing docs/store-assets/feature-graphic-1024x500.png"
fi

echo
echo "==> Summary: ${PASS} passed, ${FAIL} failed"
echo "==> Note: Upload signing keystore (release AAB), hosted Privacy Policy HTTPS URL,"
echo "    Firebase SHA-1/SHA-256 registration, and physical-device QA remain manual external steps."
[[ "${FAIL}" -eq 0 ]]
