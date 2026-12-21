#!/usr/bin/env bash
set -euo pipefail

# Локальный скрипт сборки и подписи release APK для «Домино UMEDJON» v1.6.0

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/android-sdk}}"
BUILD_TOOLS="${SDK_ROOT}/build-tools/34.0.0"
PLATFORM_JAR="${SDK_ROOT}/platforms/android-34/android.jar"

AAPT2="${BUILD_TOOLS}/aapt2"
D8="${BUILD_TOOLS}/d8"
ZIPALIGN="${BUILD_TOOLS}/zipalign"
APKSIGNER="${BUILD_TOOLS}/apksigner"

KEYSTORE="${PROJECT_DIR}/keystore/domino-umedjon-release.p12"
STORE_PASS="${STORE_PASS:-}"
KEY_ALIAS="domino_umedjon"
KEY_PASS="${KEY_PASS:-}"

BUILD_DIR="${PROJECT_DIR}/build_local"
OUT_APK="${PROJECT_DIR}/Domino-UMEDJON-1.6.0-release.apk"

for tool in "$AAPT2" "$D8" "$ZIPALIGN" "$APKSIGNER" "$PLATFORM_JAR"; do
    if [ ! -e "$tool" ]; then
        echo "ОШИБКА: Не найден $tool (проверьте ANDROID_HOME)"
        exit 1
    fi
done

rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR/res_compiled" "$BUILD_DIR/gen" "$BUILD_DIR/classes" "$BUILD_DIR/dex"

"$AAPT2" compile --dir "${PROJECT_DIR}/app/src/main/res" -o "$BUILD_DIR/res_compiled/resources.zip"

"$AAPT2" link \
    -I "$PLATFORM_JAR" \
    --manifest "${PROJECT_DIR}/app/src/main/AndroidManifest.xml" \
    --java "$BUILD_DIR/gen" \
    --min-sdk-version 21 \
    --target-sdk-version 34 \
    --version-code 10 \
    --version-name "1.6.0" \
    -o "$BUILD_DIR/unaligned.apk" \
    "$BUILD_DIR/res_compiled/resources.zip"

find "${PROJECT_DIR}/app/src/main/java" "$BUILD_DIR/gen" -name "*.java" > "$BUILD_DIR/sources.txt"
javac --release 8 -encoding UTF-8 -classpath "$PLATFORM_JAR" -d "$BUILD_DIR/classes" @"$BUILD_DIR/sources.txt"

CLASS_FILES=()
while IFS= read -r -d '' f; do
    CLASS_FILES+=("$f")
done < <(find "$BUILD_DIR/classes" -name "*.class" -print0)

"$D8" --release --min-api 21 --lib "$PLATFORM_JAR" --output "$BUILD_DIR/dex" "${CLASS_FILES[@]}"

cp "$BUILD_DIR/unaligned.apk" "$BUILD_DIR/unsigned.apk"
(cd "$BUILD_DIR/dex" && zip -q -j "$BUILD_DIR/unsigned.apk" classes.dex)

"$ZIPALIGN" -f -p 4 "$BUILD_DIR/unsigned.apk" "$BUILD_DIR/aligned.apk"

"$APKSIGNER" sign \
    --ks "$KEYSTORE" \
    --ks-type PKCS12 \
    --ks-key-alias "$KEY_ALIAS" \
    --ks-pass "pass:${STORE_PASS}" \
    --key-pass "pass:${KEY_PASS}" \
    --v1-signing-enabled true \
    --v2-signing-enabled true \
    --v3-signing-enabled true \
    --out "$OUT_APK" \
    "$BUILD_DIR/aligned.apk"

"$APKSIGNER" verify --verbose "$OUT_APK"
echo "==> ГОТОВО! Подписанный APK создан: $OUT_APK"
