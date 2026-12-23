# Postęp prac

Specyfikacja: https://claude.ai/artifact/88XNDwZzTUGnCE6tkuvMHf

| Etap | Stan |
|---|---|
| 0. Szkielet projektu i testów | ukończony 2026-12-23 |
| 1. Silnik pobierania w telefonie | ukończony 2026-12-23 |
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

## Etap 1

Zrobione: `DownloadEngine` (pakiet `engine`) na youtubedl-android 0.18.1 i tymczasowy ekran prób z polem na link (`TrialScreen`, `TrialViewModel`), który zastąpi Historia.

Jak działa silnik:

- `yt-dlp --dump-json` podaje formaty, `FormatSelector` wybiera, a drugie uruchomienie pobiera przez `--load-info-json`. Gotowy plik zawsze sprawdza Android (`MediaFiles.inspect`), bo serwisy często nie podają kodeków.
- Kolejność wyboru: H.264 do 1080p (krótszy bok) i do 100 MB, potem niższa rozdzielczość, na końcu konwersja. Limit to 100 000 000 bajtów razem z dźwiękiem.
- Gdy nie ma osobnej ścieżki dźwięku, wygrywa format z dźwiękiem, nawet o niższej rozdzielczości.
- Z posta z kilkoma filmami pobieramy pierwszy.
- `download()` zwraca folder w `noBackupFilesDir/work` i oddaje go wywołującemu. Start silnika czyści cały folder `work`, więc plik trzeba wcześniej przenieść (etap 3: do galerii).
- Aktualizacja yt-dlp jest własna, nie z biblioteki: raz na dobę, z sumą SHA-256 i podmianą dopiero po zakończeniu trwających pobrań. Po `SERVICE_CHANGED` lub `UNKNOWN` silnik aktualizuje się i ponawia raz.
- Kody błędów są w `ErrorCode`. Teksty po polsku dla użytkownika należą do etapu 2.
- Logi `ClipBridge` opisują formaty i wybór, bez adresów plików.

Decyzje:

- Licencja repozytorium: GPL-3.0, bo taką ma youtubedl-android, a APK są publiczne.
- Wydanie zawiera tylko arm64-v8a, wersja testowa tylko x86_64 (emulator w CI). APK ma około 80 MB, a po instalacji silnik rozpakowuje się na dysk.
- Testy na emulatorze uruchamiają prawdziwy silnik na własnych filmach z lokalnego serwera, bez internetu.

Sprawdzone na telefonie (Galaxy S25, Android 17, APK 0.1.9, yt-dlp 2026.12.12, bez konta w żadnym serwisie):

| Serwis | Link | Wynik |
|---|---|---|
| TikTok | `@pokemonlife22/video/7059698374567611694` | MP4 576x1024, 6 s, 0,7 MB, z dźwiękiem, 2 s pracy |
| Instagram | `reel/CDUMkliABpa` | MP4 720x1280, 14 s, 3,3 MB, z dźwiękiem, 4 s pracy |
| Instagram | `reel/Chunk8-jurw` | MP4 720x1280, 5 s, 1,9 MB, serwis nie podaje dźwięku |
| YouTube Shorts | `shorts/BGQWPY4IigY` | MP4 608x1080, 14 s, 2,0 MB, z dźwiękiem, 11 s pracy |
| Facebook | `reel/1195289147628387` | MP4 480x848, 10 s, 0,6 MB, bez dźwięku |
| Facebook | `reel/1388064706077874` | `LOGIN_REQUIRED` (ograniczenie wiekowe) |
| X | `captainamerica/status/719944021058060289` | MP4 1280x720, 3 s, 0,5 MB, z dźwiękiem, 2 s pracy |

W wersji 0.1.6 sprawdzone też: TikTok `@leenabhushan/video/6748451240264420610` dał `GEO_BLOCKED`, a X `BAKKOOONN/status/1696256659889565950` (GIF, wymaga konta) dał `NO_VIDEO`. Anulowanie działa, a aktualizacje APK 0.1.3 → 0.1.6 → 0.1.9 przeszły bez odinstalowania.

Zostało do sprawdzenia przy okazji:

- Dźwięk z Facebooka: jedyny pobrany film był niemy i serwis nie podał ścieżki dźwięku. Potrzebny publiczny film, który na pewno ma dźwięk (etap 3).
- GIF z X na telefonie: rozpoznawanie ma test jednostkowy, ale brakuje publicznego posta z GIF-em (etap 5).
- Konwersja była sprawdzona tylko na emulatorze, bo żaden z linków jej nie wymagał.
