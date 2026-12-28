#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
sdk=${ANDROID_HOME:?Set ANDROID_HOME}
tools="$sdk/build-tools/36.0.0"
jar="$sdk/platforms/android-36/android.jar"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/classes"
javac --release 17 -classpath "$jar" -d "$tmp/classes" ./*.java
"$tools/d8" --min-api 31 --lib "$jar" --output "$tmp" "$tmp"/classes/dev/cybersentinel/transcript/*.class
"$tools/aapt2" link -I "$jar" --manifest AndroidManifest.xml -o "$tmp/LiveTest.apk"
(cd "$tmp" && zip -q LiveTest.apk classes.dex)
"$tools/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android "$tmp/LiveTest.apk"
"$tools/apksigner" verify "$tmp/LiveTest.apk"
mkdir -p ../../../out/sim-audio
cp "$tmp/LiveTest.apk" ../../../out/sim-audio/CyberSentinel-Live-Test.apk
