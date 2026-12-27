#!/usr/bin/env bash
# Helper to generate your private Google Play upload keystore LOCALLY and upload
# signing secrets to GitHub Actions via `gh secret set`.
# NEVER run this inside CI or commit the generated .jks file.
set -euo pipefail

KEYSTORE_DIR="${HOME}/.android-signing"
KEYSTORE_PATH="${KEYSTORE_DIR}/android-automation-upload.jks"
KEY_ALIAS="upload"

echo "==> Creating keystore directory: ${KEYSTORE_DIR}"
mkdir -p "${KEYSTORE_DIR}"
chmod 700 "${KEYSTORE_DIR}"

if [[ ! -f "${KEYSTORE_PATH}" ]]; then
  echo "==> Generating RSA-4096 upload keystore (you will be prompted for passwords & DN)..."
  keytool -genkeypair -v \
    -keystore "${KEYSTORE_PATH}" \
    -storetype PKCS12 \
    -keyalg RSA \
    -keysize 4096 \
    -validity 10000 \
    -alias "${KEY_ALIAS}"
else
  echo "==> Reusing existing keystore at ${KEYSTORE_PATH}"
fi

echo
echo "==> Copy these SHA-1 / SHA-256 fingerprints into Firebase Console & Google Play Console:"
keytool -list -v -keystore "${KEYSTORE_PATH}" -alias "${KEY_ALIAS}" | grep -E "SHA1:|SHA256:" || true

if command -v gh >/dev/null 2>&1; then
  echo
  read -r -p "Upload signing secrets to the current GitHub repo now via 'gh secret set'? [y/N] " CONFIRM
  if [[ "${CONFIRM}" =~ ^[Yy]$ ]]; then
    read -r -s -p "Enter keystore password: " STORE_PASS; echo
    read -r -s -p "Enter key password (press Enter if same as keystore password): " KEY_PASS; echo
    KEY_PASS="${KEY_PASS:-${STORE_PASS}}"

    if base64 --help 2>&1 | grep -q -- "-w"; then
      base64 -w 0 "${KEYSTORE_PATH}" | gh secret set ANDROID_UPLOAD_KEYSTORE_B64
    else
      base64 < "${KEYSTORE_PATH}" | tr -d '\n' | gh secret set ANDROID_UPLOAD_KEYSTORE_B64
    fi
    printf "%s" "${STORE_PASS}" | gh secret set ANDROID_KEYSTORE_PASSWORD
    printf "%s" "${KEY_ALIAS}" | gh secret set ANDROID_KEY_ALIAS
    printf "%s" "${KEY_PASS}" | gh secret set ANDROID_KEY_PASSWORD

    echo "==> Optional: To enable Play Internal Testing uploads on v* tags, also run:"
    echo "    gh secret set PLAY_SERVICE_ACCOUNT_JSON < /path/to/play-service-account.json"
    echo "    gh variable set ENABLE_PLAY_DEPLOY --body true"
    echo "==> Done! Back up ${KEYSTORE_PATH} to two offline encrypted locations."
  fi
else
  echo
  echo "Install GitHub CLI (https://cli.github.com/) or paste these secrets manually in GitHub -> Settings -> Secrets:"
  echo "  ANDROID_UPLOAD_KEYSTORE_B64  (base64 -w 0 ${KEYSTORE_PATH})"
  echo "  ANDROID_KEYSTORE_PASSWORD"
  echo "  ANDROID_KEY_ALIAS            (${KEY_ALIAS})"
  echo "  ANDROID_KEY_PASSWORD"
  echo "  PLAY_SERVICE_ACCOUNT_JSON    (optional, for Play Internal Testing uploads)"
fi
