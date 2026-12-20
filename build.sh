#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"

sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}
bt="$sdk/build-tools/34.0.0"
jar="$sdk/platforms/android-34/android.jar"
src=app/src/main
if [[ ! -f "$jar" || ! -f "$bt/core-lambda-stubs.jar" ]]; then
  echo "Missing Android SDK Platform 34 or Build Tools 34.0.0 under $sdk. Check ANDROID_HOME." >&2
  exit 1
fi

mkdir -p build .private
chmod 700 .private
out=$(mktemp -d build/compile.XXXXXX)
trap 'rm -rf -- "$out"' EXIT
mkdir "$out/classes"

"$bt/aapt2" compile --dir "$src/res" -o "$out/res.zip"
"$bt/aapt2" link -I "$jar" --manifest "$src/AndroidManifest.xml" \
  --java "$out" -o "$out/base.apk" "$out/res.zip"
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$jar:$bt/core-lambda-stubs.jar" \
  -d "$out/classes" "$src"/java/family/screenbreak/*.java "$out"/family/screenbreak/R.java
"$bt/d8" --min-api 26 --lib "$jar" --output "$out" "$out"/classes/family/screenbreak/*.class
(cd "$out" && zip -q base.apk classes.dex)
"$bt/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"

(
  umask 077
  if [[ ! -e .private/tv.jks && ! -e .private/key.pass ]]; then
    openssl rand -hex 24 > .private/key.pass
    keytool -genkeypair -keystore .private/tv.jks -storepass:file .private/key.pass \
      -alias family -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Family TV"
  elif [[ ! -s .private/tv.jks || ! -s .private/key.pass ]]; then
    echo "Incomplete signing files. Restore .private/tv.jks and .private/key.pass from the same backup." >&2
    exit 1
  fi
  "$bt/apksigner" sign --ks .private/tv.jks --ks-pass file:.private/key.pass \
    --out build/ScreenBreak.apk "$out/aligned.apk"
)
"$bt/apksigner" verify --verbose build/ScreenBreak.apk
