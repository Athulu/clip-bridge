#!/usr/bin/env python3
"""Przygotowuje pliki wydania na GitHubie: APK, wersja.json (czyta go aplikacja) i opis.

    scripts/release-files.py <folder z app-release.apk> <folder wynikowy>

Nazwy plików i pola wersja.json odczytuje AppRelease.kt, także w już zainstalowanych wersjach.
"""
import hashlib
import json
import shutil
import sys
from pathlib import Path

built, target = Path(sys.argv[1]), Path(sys.argv[2])
version = json.loads((built / "output-metadata.json").read_text())["elements"][0]
name, code = version["versionName"], version["versionCode"]

# 0.2.31 to wydanie 0.2 z przebiegu CI numer 31.
notes = Path(__file__).parent.parent / "docs" / "releases" / f"{name.rpartition('.')[0]}.md"
if not notes.is_file():
    sys.exit(f"::error::Brak opisu wydania: {notes.name} w docs/releases.")
text = notes.read_text(encoding="utf-8").strip()

target.mkdir(parents=True, exist_ok=True)
apk = target / f"clip-bridge-{name}.apk"
shutil.copyfile(built / version["outputFile"], apk)
description = {
    "versionCode": code,
    "versionName": name,
    "size": apk.stat().st_size,
    "sha256": hashlib.sha256(apk.read_bytes()).hexdigest(),
    "notes": text,
}
(target / "wersja.json").write_text(json.dumps(description, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
(target / "opis.md").write_text(text + "\n", encoding="utf-8")
print(f"Pliki wydania {name}: OK")
