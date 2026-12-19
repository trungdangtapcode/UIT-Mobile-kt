#!/usr/bin/env bash
set -euo pipefail

cd -- "$(dirname -- "$0")"
export JAVA_HOME="${DEMO_JDK:-${JAVA_HOME:-/tmp/uit-jdk}}"
export PATH="$JAVA_HOME/bin:$PATH"
sdk="${DEMO_ANDROID_SDK:-${ANDROID_SDK_ROOT:-/tmp/uit-android-sdk}}"
tools="$sdk/build-tools/35.0.0"
platform="$sdk/platforms/android-35/android.jar"
host="${APP_LINK_HOST:-}"

for required in "$JAVA_HOME/bin/javac" "$tools/aapt2" "$tools/d8" "$tools/zipalign" "$tools/apksigner"; do
    if [[ ! -x "$required" ]]; then
        printf 'Missing executable: %s\n' "$required" >&2
        exit 1
    fi
done
if [[ ! -f "$platform" ]]; then
    printf 'Missing Android platform: %s\n' "$platform" >&2
    exit 1
fi

mkdir -p build
scratch="$(mktemp -d "$PWD/build/.work.XXXXXX")"
trap 'rm -rf -- "$scratch"' EXIT
mkdir -p "$scratch/generated" "$scratch/classes" "$scratch/dex" "$scratch/tests"
python3 tools/prepare.py configure "$host" "$scratch"

"$tools/aapt2" compile --dir res -o "$scratch/resources.zip"
"$tools/aapt2" link -I "$platform" --manifest "$scratch/AndroidManifest.xml" \
    --java "$scratch/generated" -o "$scratch/unsigned.apk" "$scratch/resources.zip"

javac -encoding UTF-8 --release 8 -classpath "$platform" -d "$scratch/classes" \
    src/vn/edu/uit/se114/applinksdemo/*.java \
    "$scratch/generated"/vn/edu/uit/se114/applinksdemo/*.java
javac -encoding UTF-8 --release 8 -classpath "$scratch/classes" -d "$scratch/tests" \
    test/LinkRouterTest.java
java -cp "$scratch/classes:$scratch/tests" vn.edu.uit.se114.applinksdemo.LinkRouterTest
jar cf "$scratch/classes.jar" -C "$scratch/classes" .
"$tools/d8" --min-api 23 --lib "$platform" --output "$scratch/dex" "$scratch/classes.jar"
python3 tools/prepare.py dex "$scratch"
"$tools/zipalign" -f 4 "$scratch/unsigned.apk" "$scratch/aligned.apk"

key="$PWD/build/demo-signing.p12"
if [[ ! -e "$key" ]]; then
    (
        umask 077
        keytool -genkeypair -keystore "$key" -storetype PKCS12 \
            -storepass android -keypass android -alias se114-demo \
            -keyalg RSA -keysize 2048 -validity 3650 \
            -dname 'CN=SE114 Seminar Demo, O=Local Demo, C=VN'
    )
fi
"$tools/apksigner" sign --ks "$key" --ks-key-alias se114-demo \
    --ks-pass pass:android --key-pass pass:android --out "$scratch/signed.apk" "$scratch/aligned.apk"
"$tools/apksigner" verify --verbose --print-certs "$scratch/signed.apk" > "$scratch/apksigner.txt"
"$tools/zipalign" -c 4 "$scratch/signed.apk"
"$tools/aapt2" dump badging "$scratch/signed.apk" > "$scratch/badging.txt"
"$tools/aapt2" dump xmltree "$scratch/signed.apk" --file AndroidManifest.xml > "$scratch/manifest.txt"
python3 tools/prepare.py evidence "$host" "$scratch"

output=build
name=SE114-App-Links-Demo.apk
if [[ -n "$host" ]]; then
    output=build/https
    name=SE114-App-Links-Demo-HTTPS.apk
    mkdir -p "$output/website/.well-known"
    cp "$scratch/assetlinks.json" "$output/website/.well-known/"
    cp website/event-114.html "$output/website/"
fi
cp "$scratch/AndroidManifest.xml" "$output/AndroidManifest.generated.xml"
cp "$scratch/"{apksigner,badging,manifest}.txt "$output/"
mv "$scratch/signed.apk" "$output/$name"
(
    cd -- "$output"
    sha256sum "$name" > SHA256SUMS
    cat SHA256SUMS
)
printf 'Installable APK: %s/%s\n' "$output" "$name"
