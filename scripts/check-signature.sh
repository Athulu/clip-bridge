#!/usr/bin/env bash
# Sprawdza, że APK jest podpisany stałym kluczem Clip Bridge.
# Inny klucz oznaczałby, że nowej wersji nie da się zainstalować na poprzedniej.
set -euo pipefail

expected="e74cd35ebc350cbe302172ce60a9858dc4ea00471e67c4c98a83ce08a320418e"
apk="${1:?Podaj ścieżkę do APK}"
apksigner="$(ls -d "${ANDROID_HOME:?}"/build-tools/*/apksigner | sort -V | tail -1)"
output="$("$apksigner" verify --print-certs "$apk")"

if ! grep -qi "certificate SHA-256 digest: $expected" <<<"$output"; then
  echo "APK ma inny podpis niż stały klucz Clip Bridge:" >&2
  echo "$output" >&2
  exit 1
fi
echo "Podpis APK: OK"
