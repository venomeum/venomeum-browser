#!/bin/bash
# Venomeum Browser build — no Gradle: aapt2 + javac + d8 + apksigner.
# Reuses the Venomeum Wallet toolchain + official signer (same keystore,
# referenced in place, never copied into this repo).
set -euo pipefail
cd "$(dirname "$0")/.."
MOBILE="$PWD"
WALLET_TC="$MOBILE/../../venomeum-wallet/mobile/toolchain"
TC="${VENOMEUM_TOOLCHAIN:-$WALLET_TC}"
export JAVA_HOME="$TC/jdk"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$TC/android-sdk/build-tools/34.0.0"
ANDROID_JAR="$TC/android-sdk/platforms/android-34/android.jar"
OUT="$MOBILE/build"
rm -rf "$OUT"; mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/res-compiled" "$OUT/gen"

"$BT/aapt2" compile --dir app/src/main/res -o "$OUT/res-compiled/res.zip"
"$BT/aapt2" link -o "$OUT/unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest app/src/main/AndroidManifest.xml \
  -A app/src/main/assets \
  --java "$OUT/gen" \
  --version-code 12 --version-name 0.4.6 \
  --min-sdk-version 26 --target-sdk-version 34 \
  "$OUT/res-compiled/res.zip"
javac -encoding UTF-8 -source 17 -target 17 -cp "$ANDROID_JAR" -d "$OUT/classes" \
  $(find "$OUT/gen" -name '*.java') \
  app/src/main/java/io/venomeum/browser/MainActivity.java \
  app/src/main/java/io/venomeum/browser/BrowserLogic.java
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$OUT/dex" \
  $(find "$OUT/classes" -name '*.class')
cd "$OUT/dex" && zip -q "$OUT/unsigned.apk" classes.dex && cd "$MOBILE"
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

KS_DIR="$MOBILE/../../venomeum-wallet/mobile/.keys"
if [ ! -f "$KS_DIR/release.keystore" ]; then
  echo "Official Venomeum keystore not found at wallet workspace" >&2; exit 1
fi
PW=$(cat "$KS_DIR/keystore-password.txt")
mkdir -p ~/workspace/your_files
"$BT/apksigner" sign --ks "$KS_DIR/release.keystore" --ks-key-alias venomeum \
  --ks-pass "pass:$PW" --key-pass "pass:$PW" \
  --out ~/workspace/your_files/venomeum-browser-v0.4.6.apk "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose --print-certs ~/workspace/your_files/venomeum-browser-v0.4.6.apk
"$BT/aapt2" dump badging ~/workspace/your_files/venomeum-browser-v0.4.6.apk | awk 'NR<=5'
ls -lh ~/workspace/your_files/venomeum-browser-v0.4.6.apk
sha256sum ~/workspace/your_files/venomeum-browser-v0.4.6.apk
