#!/usr/bin/env bash
# Gutenberg Reader (Android): run the tests, build the store deliverables and sign them.
#
#   scripts/release.sh [command]
#
# Commands (default: all = test build sign verify):
#   test      unit tests and lint; the device tests too when ANDROID_SERIAL names a device
#   build     release App Bundle (.aab) and APK, unsigned, minified with R8
#   sign      sign them for the stores:
#               Google Play  -> AAB signed with your *upload* key (Play App Signing re-signs it)
#               APK stores   -> zipaligned APK signed with your key (v2 + v3 signatures): Amazon
#                               Appstore, Samsung Galaxy Store, Huawei AppGallery, GitHub/direct
#             (F-Droid builds and signs from source; it needs no artifact from here.)
#   verify    check the signatures and print the certificate fingerprints and checksums
#   all       test, build, sign, verify
#   keystore  create an upload keystore once (interactive), outside the project
#
# Signing settings, from the environment or from keystore.properties in the project root
# (never commit it; it is in .gitignore):
#   GR_KEYSTORE        path to the keystore (.jks), e.g. ~/keys/gutenberg-reader-upload.jks
#   GR_KEY_ALIAS       key alias (default: upload)
#   GR_KEYSTORE_PASS   keystore password (asked for if unset)
#   GR_KEY_PASS        key password (default: the keystore password)
# Versions (every Google Play upload needs a higher version code):
#   VERSION_CODE       integer, default 1
#   VERSION_NAME       e.g. 1.1, default 1.0
# Tests:
#   ANDROID_SERIAL     run the device tests on this device only (see `adb devices`). Unset:
#                      device tests are skipped. Never runs on every connected device.
#   SKIP_TESTS=1       `all` without the tests
#
# Outputs: dist/android/<versionName>-<versionCode>/

set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

VERSION_CODE="${VERSION_CODE:-1}"
VERSION_NAME="${VERSION_NAME:-1.0}"
DIST="$ROOT/dist/android/$VERSION_NAME-$VERSION_CODE"
NAME="gutenberg-reader-$VERSION_NAME"
GRADLE=(./gradlew --console=plain -PversionCode="$VERSION_CODE" -PversionName="$VERSION_NAME")

step() { printf '\n\033[1m==> %s\033[0m\n' "$*"; }
die() { printf '\033[31merror:\033[0m %s\n' "$*" >&2; exit 1; }

# --- tools ---------------------------------------------------------------------------------

if [[ -z "${JAVA_HOME:-}" && -x /usr/libexec/java_home ]]; then
  JAVA_HOME="$(/usr/libexec/java_home 2>/dev/null || true)"; export JAVA_HOME
fi
if [[ -z "${ANDROID_HOME:-}" ]]; then
  ANDROID_HOME="$(sed -n 's/^sdk\.dir=//p' local.properties 2>/dev/null | head -1)"
  [[ -n "$ANDROID_HOME" ]] || ANDROID_HOME="$HOME/Library/Android/sdk"
  export ANDROID_HOME
fi
ADB="$ANDROID_HOME/platform-tools/adb"
build_tools() {
  local dir
  dir="$(ls -d "$ANDROID_HOME"/build-tools/* 2>/dev/null | sort -V | tail -1)"
  [[ -n "$dir" ]] || die "no Android build-tools in $ANDROID_HOME (sdkmanager \"build-tools;35.0.0\")"
  echo "$dir"
}

AAB_UNSIGNED="app/build/outputs/bundle/release/app-release.aab"
APK_UNSIGNED="app/build/outputs/apk/release/app-release-unsigned.apk"
AAB_SIGNED="$DIST/$NAME-google-play.aab"
APK_SIGNED="$DIST/$NAME.apk"

# --- signing settings ----------------------------------------------------------------------

load_signing() {
  if [[ -f keystore.properties ]]; then
    # Simple key=value lines; values may not contain newlines.
    while IFS='=' read -r key value; do
      key="${key// /}"
      [[ -z "$key" || "$key" == \#* ]] && continue
      case "$key" in
        GR_KEYSTORE|GR_KEY_ALIAS|GR_KEYSTORE_PASS|GR_KEY_PASS)
          [[ -n "${!key:-}" ]] || export "$key=$value" ;;
      esac
    done < keystore.properties
  fi
  GR_KEYSTORE="${GR_KEYSTORE:-}"
  GR_KEYSTORE="${GR_KEYSTORE/#\~/$HOME}"
  [[ -n "$GR_KEYSTORE" ]] || die "set GR_KEYSTORE (or keystore.properties) to your upload keystore; create one with: scripts/release.sh keystore"
  [[ -f "$GR_KEYSTORE" ]] || die "keystore not found: $GR_KEYSTORE"
  export GR_KEY_ALIAS="${GR_KEY_ALIAS:-upload}"
  if [[ -z "${GR_KEYSTORE_PASS:-}" ]]; then
    read -r -s -p "Keystore password: " GR_KEYSTORE_PASS; echo
  fi
  export GR_KEYSTORE_PASS
  export GR_KEY_PASS="${GR_KEY_PASS:-$GR_KEYSTORE_PASS}"
  # Passwords reach the tools through the environment, never the command line.
  keytool -list -keystore "$GR_KEYSTORE" -storepass:env GR_KEYSTORE_PASS -alias "$GR_KEY_ALIAS" >/dev/null 2>&1 \
    || die "can't open key '$GR_KEY_ALIAS' in $GR_KEYSTORE (wrong alias or password?)"
}

# --- commands ------------------------------------------------------------------------------

cmd_test() {
  step "Unit tests and lint"
  "${GRADLE[@]}" testDebugUnitTest lintDebug

  if [[ -z "${ANDROID_SERIAL:-}" ]]; then
    step "Device tests skipped (set ANDROID_SERIAL to a device from 'adb devices' to run them)"
    return
  fi
  "$ADB" -s "$ANDROID_SERIAL" get-state >/dev/null 2>&1 || die "device $ANDROID_SERIAL is not connected"
  step "Device tests on $ANDROID_SERIAL"
  "${GRADLE[@]}" assembleDebug assembleDebugAndroidTest
  # Installed on this one device only: connectedAndroidTest would use every connected device.
  local apk result
  for apk in app/build/outputs/apk/debug/app-debug.apk app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk; do
    result="$("$ADB" -s "$ANDROID_SERIAL" install -r -t "$apk" 2>&1)" || {
      echo "$result" | tail -1
      die "couldn't install $(basename "$apk") on $ANDROID_SERIAL. A release build (other key or higher version) may be installed there; if it holds nothing you need: adb -s $ANDROID_SERIAL uninstall com.gutenbergreader"
    }
  done
  local out
  out="$("$ADB" -s "$ANDROID_SERIAL" shell am instrument -w com.gutenbergreader.test/androidx.test.runner.AndroidJUnitRunner 2>&1)"
  echo "$out" | grep -E '^(OK|FAILURES|Tests run|Time)|^[0-9]+\) |Error' || true
  grep -q '^OK (' <<<"$out" || die "device tests failed"
}

cmd_build() {
  step "Release bundle and APK ($VERSION_NAME, code $VERSION_CODE)"
  "${GRADLE[@]}" clean bundleRelease assembleRelease
  [[ -f "$AAB_UNSIGNED" && -f "$APK_UNSIGNED" ]] || die "release outputs missing"
  ls -l "$AAB_UNSIGNED" "$APK_UNSIGNED"
}

cmd_sign() {
  [[ -f "$AAB_UNSIGNED" && -f "$APK_UNSIGNED" ]] || die "nothing to sign; run: scripts/release.sh build"
  load_signing
  local bt; bt="$(build_tools)"
  mkdir -p "$DIST"

  step "Google Play: App Bundle signed with the upload key"
  jarsigner -sigalg SHA256withRSA -digestalg SHA-256 \
    -keystore "$GR_KEYSTORE" -storepass:env GR_KEYSTORE_PASS -keypass:env GR_KEY_PASS \
    -signedjar "$AAB_SIGNED" "$AAB_UNSIGNED" "$GR_KEY_ALIAS" >/dev/null
  echo "$AAB_SIGNED"

  step "APK stores: zipaligned, then signed (apksigner picks v2/v3 for minSdk 26)"
  local aligned="$DIST/.aligned.apk"
  "$bt/zipalign" -f -p 4 "$APK_UNSIGNED" "$aligned"
  "$bt/apksigner" sign --ks "$GR_KEYSTORE" --ks-key-alias "$GR_KEY_ALIAS" \
    --ks-pass env:GR_KEYSTORE_PASS --key-pass env:GR_KEY_PASS \
    --out "$APK_SIGNED" "$aligned"
  rm -f "$aligned" "$APK_SIGNED.idsig"
  echo "$APK_SIGNED"
}

cmd_verify() {
  [[ -f "$AAB_SIGNED" && -f "$APK_SIGNED" ]] || die "nothing signed yet; run: scripts/release.sh sign"
  local bt; bt="$(build_tools)"

  step "App Bundle signature"
  # Not -strict: Android signing keys are self-signed by design, which -strict rejects.
  jarsigner -verify "$AAB_SIGNED" | grep -q '^jar verified' || die "the App Bundle signature doesn't verify"
  echo "jar verified"
  keytool -printcert -jarfile "$AAB_SIGNED" | grep -E 'Owner|SHA256:' | head -2

  step "APK alignment and signatures"
  "$bt/zipalign" -c -p 4 "$APK_SIGNED" && echo "zip-aligned"
  "$bt/apksigner" verify --verbose --print-certs "$APK_SIGNED" | grep -E '^Verified using|Signer #1 certificate (DN|SHA-256)'

  step "Checksums"
  (cd "$DIST" && shasum -a 256 "$(basename "$AAB_SIGNED")" "$(basename "$APK_SIGNED")" | tee SHA256SUMS)
  printf '\nUpload %s to Google Play Console;\nuse %s for APK stores.\n' "$AAB_SIGNED" "$APK_SIGNED"
}

cmd_keystore() {
  local path="${GR_KEYSTORE:-$HOME/.android/gutenberg-reader-upload.jks}"
  path="${path/#\~/$HOME}"
  [[ -e "$path" ]] && die "$path already exists; refusing to overwrite a signing key"
  step "Creating an upload key in $path"
  echo "Keep this file and its passwords safe and backed up: without them you can't publish"
  echo "updates under the same key (Google Play can reset a lost *upload* key on request)."
  keytool -genkeypair -v -keystore "$path" -alias "${GR_KEY_ALIAS:-upload}" \
    -keyalg RSA -keysize 4096 -validity 10000
  printf '\nThen: export GR_KEYSTORE=%s\n' "$path"
}

case "${1:-all}" in
  test) cmd_test ;;
  build) cmd_build ;;
  sign) cmd_sign ;;
  verify) cmd_verify ;;
  keystore) cmd_keystore ;;
  all)
    [[ "${SKIP_TESTS:-}" == 1 ]] || cmd_test
    cmd_build; cmd_sign; cmd_verify ;;
  -h|--help|help) sed -n '2,36p' "$0" | sed 's/^# \{0,1\}//' ;;
  *) die "unknown command '$1' (test, build, sign, verify, all, keystore)" ;;
esac
