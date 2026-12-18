#!/usr/bin/env bash
# Compila y firma Puesto Inteligente sin Gradle (útil en Termux o en cualquier
# equipo con JDK 17+, android.jar (API 35), aapt2, d8, apksigner y zip).
#
# Uso:
#   tools/build-termux.sh
# Variables opcionales:
#   ANDROID_JAR   ruta a android.jar (API 35)
#   BUILD_TOOLS   carpeta con aapt2, d8 y apksigner
#   OUT           carpeta de trabajo (por defecto $TMPDIR/puesto-build)
#   SKIP_DIST=1   no copia el APK a dist/
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PKG="com.puestointeligente.app"
VERSION_NAME="1.0.2"
VERSION_CODE="3"

# --- Localizar android.jar -------------------------------------------------
if [ -z "${ANDROID_JAR:-}" ]; then
  for p in \
    "${PREFIX:-/data/data/com.termux/files/usr}/tmp/android-sdk/platforms/android-35/android.jar" \
    "${ANDROID_HOME:-}/platforms/android-35/android.jar" \
    "${ANDROID_SDK_ROOT:-}/platforms/android-35/android.jar" \
    "$HOME/android-sdk/platforms/android-35/android.jar" \
    "/opt/android-sdk/platforms/android-35/android.jar" \
    "/usr/lib/android-sdk/platforms/android-35/android.jar"; do
    if [ -f "$p" ]; then ANDROID_JAR="$p"; break; fi
  done
fi
if [ -z "${ANDROID_JAR:-}" ] || [ ! -f "$ANDROID_JAR" ]; then
  echo "ERROR: falta android.jar (API 35). Define ANDROID_JAR=/ruta/android.jar" >&2
  exit 1
fi

find_tool() {
  local name="$1"
  if [ -n "${BUILD_TOOLS:-}" ] && [ -x "$BUILD_TOOLS/$name" ]; then
    echo "$BUILD_TOOLS/$name"; return 0
  fi
  if [ -n "${ANDROID_HOME:-}" ] && [ -x "$ANDROID_HOME/build-tools/35.0.0/$name" ]; then
    echo "$ANDROID_HOME/build-tools/35.0.0/$name"; return 0
  fi
  if command -v "$name" >/dev/null 2>&1; then
    command -v "$name"; return 0
  fi
  return 1
}

AAPT2="$(find_tool aapt2)" || { echo "ERROR: no encontré aapt2" >&2; exit 1; }
D8="$(find_tool d8)" || { echo "ERROR: no encontré d8" >&2; exit 1; }
APKSIGNER="$(find_tool apksigner)" || { echo "ERROR: no encontré apksigner" >&2; exit 1; }
command -v javac >/dev/null 2>&1 || { echo "ERROR: falta javac (JDK 17+)" >&2; exit 1; }
command -v zip >/dev/null 2>&1 || { echo "ERROR: falta zip" >&2; exit 1; }

OUT="${OUT:-${TMPDIR:-/tmp}/puesto-build}"
echo "== Puesto Inteligente $VERSION_NAME =="
echo "Proyecto:   $ROOT"
echo "android.jar: $ANDROID_JAR"
echo "Salida:     $OUT"
rm -rf "$OUT"
mkdir -p "$OUT/res" "$OUT/gen" "$OUT/classes" "$OUT/dex"

# --- 1. Manifiesto para aapt2 ---------------------------------------------
# AGP 8 exige declarar el paquete solo en build.gradle (namespace). aapt2 en
# cambio necesita package="..." en el manifiesto, así que lo inyectamos en una
# copia temporal sin tocar el archivo del repositorio.
sed "0,/<manifest /s//<manifest package=\"$PKG\" /" \
  "$ROOT/app/src/main/AndroidManifest.xml" > "$OUT/AndroidManifest.xml"

# --- 2. Recursos -----------------------------------------------------------
"$AAPT2" compile --dir "$ROOT/app/src/main/res" -o "$OUT/res/resources.zip"
"$AAPT2" link \
  -o "$OUT/base.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$OUT/AndroidManifest.xml" \
  -R "$OUT/res/resources.zip" \
  --java "$OUT/gen" \
  --min-sdk-version 26 \
  --target-sdk-version 35 \
  --version-code "$VERSION_CODE" \
  --version-name "$VERSION_NAME" \
  --auto-add-overlay

# --- 3. Java -> .class -----------------------------------------------------
echo "-- Compilando Java --"
find "$ROOT/app/src/main/java" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac --release 17 -encoding UTF-8 -classpath "$ANDROID_JAR" -d "$OUT/classes" @"$OUT/sources.txt"

# --- 4. .class -> classes.dex ---------------------------------------------
echo "-- Convirtiendo a DEX --"
find "$OUT/classes" -name '*.class' > "$OUT/classes.txt"
"$D8" --release --lib "$ANDROID_JAR" --min-api 26 --output "$OUT/dex" @"$OUT/classes.txt"

# --- 5. Empaquetar y firmar ------------------------------------------------
echo "-- Empaquetando APK --"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
( cd "$OUT/dex" && zip -q -X "$OUT/unsigned.apk" classes.dex )

KS="$ROOT/app/puesto-release.jks"
echo "-- Firmando --"
"$APKSIGNER" sign \
  --ks "$KS" \
  --ks-key-alias puesto \
  --ks-pass pass:puesto-inteligente \
  --key-pass pass:puesto-inteligente \
  --min-sdk-version 26 \
  --out "$OUT/puesto-inteligente.apk" \
  "$OUT/unsigned.apk"
"$APKSIGNER" verify --verbose "$OUT/puesto-inteligente.apk" > "$OUT/verify.txt"
grep -E "Verifies|Verified using" "$OUT/verify.txt" || true
"$AAPT2" dump badging "$OUT/puesto-inteligente.apk" | grep -E "^(package|application-label|sdkVersion|targetSdkVersion|launchable-activity):" || true

if [ "${SKIP_DIST:-0}" != "1" ]; then
  mkdir -p "$ROOT/dist"
  cp "$OUT/puesto-inteligente.apk" "$ROOT/dist/puesto-inteligente-v$VERSION_NAME.apk"
  echo "APK listo: $ROOT/dist/puesto-inteligente-v$VERSION_NAME.apk"
else
  echo "APK listo: $OUT/puesto-inteligente.apk"
fi
