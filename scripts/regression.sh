#!/usr/bin/env bash
# Pełny zestaw testów regresyjnych Clip Bridge.
#
#   scripts/regression.sh              wszystko: budowanie, analiza kodu, testy, emulator
#   scripts/regression.sh bez-emulatora  tylko część, która nie wymaga urządzenia
#   scripts/regression.sh emulator       tylko testy na emulatorze
#
# Testy na urządzeniu uruchamiają się wyłącznie na emulatorze, nigdy na podłączonym telefonie.
set -euo pipefail
cd "$(dirname "$0")/.."

mode="${1:-wszystko}"
case "$mode" in
  wszystko | bez-emulatora | emulator) ;;
  *) echo "Nieznany tryb: $mode (wszystko, bez-emulatora, emulator)" >&2; exit 2 ;;
esac

if [[ "$mode" != "bez-emulatora" ]]; then
  adb="$(command -v adb || echo "${ANDROID_HOME:-}/platform-tools/adb")"
  serial="$("$adb" devices | awk '$1 ~ /^emulator-/ && $2 == "device" { print $1; exit }')"
  if [[ -z "$serial" ]]; then
    echo "Brak uruchomionego emulatora. Uruchom go albo użyj trybu bez-emulatora." >&2
    exit 1
  fi
  export ANDROID_SERIAL="$serial"
fi

if [[ "$mode" != "emulator" ]]; then
  ./gradlew assembleDebug assembleRelease assemblePerf lintDebug lintRelease testDebugUnitTest
fi

if [[ "$mode" != "bez-emulatora" ]]; then
  if ! ./gradlew connectedDebugAndroidTest; then
    python3 scripts/show-test-failures.py >&2
    exit 1
  fi
fi

echo "Testy regresyjne ($mode): OK"
[[ "$mode" != "bez-emulatora" ]] || echo "Uwaga: testy na emulatorze NIE były uruchamiane."
