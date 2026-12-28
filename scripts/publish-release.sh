#!/usr/bin/env bash
# Publikuje wydanie z plików od release-files.py, o ile numer (np. 0.2) nie ma jeszcze wydania.
# Dzięki temu zwykłe scalenie niczego nie publikuje, a robi to dopiero podniesienie numeru w app/build.gradle.kts.
set -euo pipefail

files="${1:?Podaj folder z plikami wydania}"
name="$(jq -r .versionName "$files/wersja.json")"
series="v${name%.*}."

published="$(gh release list --limit 200 --exclude-drafts --json tagName --jq '.[].tagName')"
if existing="$(grep -F "$series" <<<"$published")"; then
  echo "Wydanie ${series%.} już jest: $existing. Nic do opublikowania."
  exit 0
fi

# gh najpierw wysyła pliki do szkicu, a potem go publikuje, więc aplikacja nie zobaczy niepełnego wydania.
gh release create "v$name" "$files/clip-bridge-$name.apk" "$files/wersja.json" \
  --title "Clip Bridge $name" --notes-file "$files/opis.md" --target "$GITHUB_SHA" --latest
