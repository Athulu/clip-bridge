# Postęp prac

Specyfikacja: https://claude.ai/artifact/88XNDwZzTUGnCE6tkuvMHf

| Etap | Stan |
|---|---|
| 0. Szkielet projektu i testów | ukończony 2026-12-23 |
| 1. Silnik pobierania w telefonie | nie zaczęty |
| 2. Baza i logika zadań | nie zaczęty |
| 3. Od Udostępnij do galerii | nie zaczęty |
| 4. Ekran Historii | nie zaczęty |
| 5. Podgląd i wysyłka z aplikacji | nie zaczęty |
| 6. Usuwanie i zgodność z galerią | nie zaczęty |
| 7. Ustawienia i wersja 1.0 | nie zaczęty |

## Jak uruchomić testy

- `scripts/regression.sh`: cały zestaw. Wymaga uruchomionego emulatora.
- `scripts/regression.sh bez-emulatora`: budowanie, lint i testy jednostkowe.
- `scripts/regression.sh emulator`: tylko testy na emulatorze.

GitHub Actions uruchamia obie części przy każdym pull requeście, na emulatorach z Androidem 10 (API 29) i 16 (API 36). Testy nigdy nie działają na podłączonym telefonie. Wersja testowa ma osobny identyfikator `pl.clipbridge.app.debug`.

## Podpis i wersje APK

- Każdy przebieg CI wystawia podpisany `app-release.apk` jako artefakt `clip-bridge-<numer>`. Numer przebiegu to `versionCode`, więc nowszy APK aktualizuje starszy.
- Klucz jest w sekretach `CLIPBRIDGE_KEYSTORE_BASE64` i `CLIPBRIDGE_KEYSTORE_PASSWORD`, a oryginał na laptopie w `C:\Users\Nikodem\.clipbridge`. Nigdy nie trafia do repozytorium.
- `scripts/check-signature.sh` przerywa CI, gdy APK ma inny podpis.
- Pull requesty z forków nie mają dostępu do sekretów, więc ich budowanie kończy się błędem podpisu.

## Etap 0

Zrobione: pusta aplikacja Compose (Material 3, tryb jasny i ciemny, kolory z tapety), testy, CI, podpis.

Decyzje:

- Identyfikator aplikacji `pl.clipbridge.app`. Nie można go zmienić bez odinstalowania aplikacji.
- Od Androida 10 (`minSdk` 29), `targetSdk` 37.
- Kopia zapasowa Androida jest wyłączona, bo Historia opisuje pliki na jednym telefonie.
- Kod nie jest zmniejszany (`isMinifyEnabled = false`). Do rozważenia w etapie 7.
- Lint traktuje ostrzeżenia jak błędy, poza regułami o nowszych wersjach bibliotek.
- Zależności idą najpierw z lustra Maven Central od Google, bo Maven Central odrzuca część zapytań z CI.

Sprawdzone na telefonie (Galaxy S25, Android 17):

- 2026-12-23: APK 0.1.2 z GitHub Actions instaluje się i uruchamia. Pokazuje właściwą wersję, bez błędów w logach.
- 2026-12-23: APK 0.1.3 aktualizuje 0.1.2 bez odinstalowania. Data pierwszej instalacji zostaje, aplikacja działa.

Zostało: nic z zakresu etapu 0.
