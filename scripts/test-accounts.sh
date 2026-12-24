#!/bin/sh
# Tests use loopback emulators, generated identities and a demo project only.
set -eu
cd "$(dirname "$0")/../backend"
export CI=1
export METADATA_SERVER_DETECTION=none
npm test
./node_modules/.bin/firebase emulators:exec --project demo-cybersentinel --only auth,firestore,functions '
  set -e
  node --test test/emulator.test.js
  cd ..
  if [ -n "${ANDROID_JAVA_HOME:-}" ]; then export JAVA_HOME="$ANDROID_JAVA_HOME"; fi
  ./gradlew --offline --max-workers=2 :app:testConnectedDebugUnitTest -PaccountEmulator=true
'
