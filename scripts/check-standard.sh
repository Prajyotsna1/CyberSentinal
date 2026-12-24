#!/bin/sh
# PRD B02. Inspect the actual APK and the matching Gradle inputs, without installing it.
set -eu
cd "$(dirname "$0")/.."
case "${1:-debug}" in
  debug) variant=StandardDebug; config=standardDebugRuntimeClasspath; path=debug/app-standard-debug.apk ;;
  release) variant=StandardRelease; config=standardReleaseRuntimeClasspath; path=release/app-standard-release-unsigned.apk ;;
  *) echo "Choose debug or release." >&2; exit 2 ;;
esac
apk="app/build/outputs/apk/standard/$path"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
./gradlew --offline ":app:assemble$variant" --dry-run > "$tmp/graph"
./gradlew --offline :app:dependencies --configuration "$config" > "$tmp/dependencies"
./gradlew --offline ":app:assemble$variant"
apkanalyzer manifest permissions "$apk" > "$tmp/permissions"
apkanalyzer manifest print "$apk" > "$tmp/manifest"
apkanalyzer dex packages --defined-only "$apk" > "$tmp/classes"
unzip -Z1 "$apk" > "$tmp/entries"

reject() {
  if grep -Ei "$2" "$tmp/$1"; then
    echo "Unexpected $1 in Standard" >&2
    exit 1
  fi
}
reject graph 'downloadScrcpy|buildCMake.*(whisper|scrcpy)'
grep -q 'buildCMake.*cs_media' "$tmp/graph"
grep -qx 'lib/arm64-v8a/libcs_media.so' "$tmp/entries"
# The small word recognizer and its vocabulary are a matched pair. Neither
# the optional Whisper packs nor evaluation recordings belong in Standard.
[ "$(unzip -p "$apk" assets/indic-words.dat | shasum -a 256 | awk '{print $1}')" = 7b2e8deadb902270ba400881280b753180ccf00b9912bfbf68d2d7b536f4a711 ]
[ "$(unzip -p "$apk" assets/indic-words.txt | shasum -a 256 | awk '{print $1}')" = 25aab27b0fbf43e1a0acda18d1cc8e5b84b08f12953e00edd767095954f39fe4 ]
[ "$(unzip -p "$apk" assets/indic-check.dat | shasum -a 256 | awk '{print $1}')" = 359390d6a538cd9e4171a4759e6dd881251e35a1a07d28f2ddc9d327377ba0dc ]
[ "$(unzip -p "$apk" assets/indic-check.txt | shasum -a 256 | awk '{print $1}')" = c7d3edc680c6d56f3bbfb0e8bc8c7c72d679bae0290cd608bc2fbd6ca0eec467 ]
[ "$(unzip -p "$apk" assets/indic-words-8k.dat | shasum -a 256 | awk '{print $1}')" = 99b0d46e47de5def188cf36d82b61c8ea8efbb85aebeb0e72284db0040fe40af ]
[ "$(unzip -p "$apk" assets/indic-check-8k.dat | shasum -a 256 | awk '{print $1}')" = 787d5c0b16caca956b1fd22779f51635cb8f28b48e8ba56a6433eec1360dcd3c ]
reject entries '^assets/audio/'
grep -qx 'lib/arm64-v8a/libonnxruntime.so' "$tmp/entries"
grep -qx 'lib/arm64-v8a/libonnxruntime4j_jni.so' "$tmp/entries"
[ "$(unzip -p "$apk" assets/indic-tokens.txt | shasum -a 256 | awk '{print $1}')" = ee60967630213f31951817ac8b402b92ec18cce80718a24a49b388e56672dfb2 ]
if [ -n "${ORG_GRADLE_PROJECT_indicModels:-}" ]; then
  [ "$(unzip -p "$apk" assets/indic_conformer_hi.onnx | shasum -a 256 | awk '{print $1}')" = 915c71e04dd7e5378a4057fdebb252b3a587188e4e99db6d7ce0909ad5ad05fa ]
  [ "$(unzip -p "$apk" assets/indic_conformer_mr.onnx | shasum -a 256 | awk '{print $1}')" = 1ea81e55c4b9b12624c9d02a5b9c1b6f7c871c78a55ff52d333f81cb5136eaf2 ]
  grep -Ev '^assets/indic_conformer_(hi|mr)\.onnx$' "$tmp/entries" > "$tmp/other"
  reject other '\.onnx$'
else
  reject entries '\.onnx$'
fi
grep -q 'com.example.scamcallmonitor.reports' "$tmp/manifest"
reject dependencies 'firebase|shizuku|scrcpy|vosk|whisper|googleid|play-services-auth|FAILED'
reject permissions '^android\.permission\.'
reject manifest 'firebase|shizuku|InCallService|ShellService|LiveCallMonitor|OtpCallTrap|onnxruntime.TelemetryInitializer'
reject classes 'com\.google\.firebase|com\.whispercpp|rikka\.shizuku|org\.vosk|com\.example\.scamcallmonitor\.(ai|cloud|integrations|services|engine|consumer|stt|lab|phone|pilot)\.|OtpCallTrap|IShellService|ILogCallback'
reject entries '^assets/exercise/|scrcpy|firebase|shizuku|whisper|vosk|libggml|ggml-|^assets/.*\.bin$|\.(traineddata|safetensors)$'
grep -q 'android:allowBackup="false"' "$tmp/manifest"
grep -q 'android:dataExtractionRules=' "$tmp/manifest"
grep -q 'package="com.example.scamcallmonitor"' "$tmp/manifest"
grep -q 'com.example.scamcallmonitor.MainActivity' "$tmp/classes"
echo "B02 passed for $apk"
