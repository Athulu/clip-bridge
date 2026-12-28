# Postęp prac

Specyfikacja: https://claude.ai/artifact/88XNDwZzTUGnCE6tkuvMHf

| Etap | Stan |
|---|---|
| 0. Szkielet projektu i testów | ukończony 2026-12-23 |
| 1. Silnik pobierania w telefonie | ukończony 2026-12-23 |
| 2. Baza i logika zadań | ukończony 2026-12-23 |
| 3. Od Udostępnij do galerii | ukończony 2026-12-23 |
| 4. Ekran Historii | ukończony 2026-12-28 |
| 5. Podgląd i wysyłka z aplikacji | ukończony 2026-12-28 |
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

## Wydania i aktualizacje w aplikacji

Życzenie użytkownika z 2026-12-28, poza etapami. Etap 7 ma rozbudować istniejący ekran Ustawień (pakiet `settings`), a nie tworzyć nowy.

Jak wydać nową wersję: w jednym pull requeście podnieś `0.2` w `versionName` (`app/build.gradle.kts`) i dodaj `docs/wydania/<numer>.md` z opisem zmian, zwykłym tekstem, bo aplikacja pokazuje go w pytaniu. Po scaleniu i zielonych testach CI samo publikuje wydanie `v<numer>.<versionCode>`. Scalenie bez zmiany numeru nic nie publikuje.

Jak działa:

- Wydanie zawiera APK i `wersja.json` (numer, rozmiar, SHA-256, opis). Aplikacja czyta `releases/latest/download/wersja.json`, bo API GitHuba ma limit zapytań. Nazw plików i pól nie wolno zmieniać: czytają je zainstalowane już wersje.
- `AppUpdates` sprawdza wydanie przy każdym otwarciu aplikacji i pyta o nowsze. „Nie teraz” zapisuje jego numer, więc następne pytanie dotyczy dopiero kolejnego wydania.
- W Ustawieniach jest ręczne sprawdzenie, aktualizacja (także odrzuconego wydania) i wyłącznik automatycznego sprawdzania.
- APK ląduje w `cacheDir/updates`, a po sprawdzeniu sumy otwiera go systemowy instalator. Przy pierwszej aktualizacji Android prosi o zgodę na instalowanie z Clip Bridge.
- Tylko typ `release` sprawdza wydania sam. Wersje do testów i pomiarów mają inny identyfikator.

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
- Konwersja była sprawdzona tylko na emulatorze, bo żaden z linków jej nie wymagał.

## Etap 2

Zrobione: pakiet `downloads` z bazą Room (`clipbridge.db`, wersja 1), logiką zadań (`DownloadRepository`), rozpoznawaniem serwisu (`Platform`) i linku (`findLink`), oraz opisy błędów po polsku (`ErrorMessages.kt`). Ekran prób się nie zmienił. Nic jeszcze nie dodaje zadań do bazy, to należy do etapu 3.

Jak działa logika zadań:

- Stan zmienia tylko `DownloadRepository`, jeden egzemplarz w `ClipBridgeApp.downloads`. Niedozwolone przejście zwraca `false` i nic nie zmienia, na przykład spóźniony postęp po Anuluj.
- Kolejność dla etapu 3: `add`, `start`, `reportProgress`, `startSaving`, `complete` albo `fail`. Po Anuluj: `cancel`, sprzątnięcie plików, `removeCancelled`. Zadania do uruchomienia daje `queued()`.
- `recover()` działa raz na uruchomienie, przed pierwszą zmianą stanu: przerwane zadania wracają do `QUEUED`, a anulowane znikają. Samo nie uruchamia pobierania, to zrobi etap 3.
- Zadanie przerwane w `SAVING` też wraca do kolejki, więc etap 3 musi sprzątnąć niedokończony zapis w galerii.
- `retry` obsługuje Ponów i Pobierz ponownie. Dla ukończonego wpisu działa tylko przy `fileMissing`, inaczej plik zostałby w galerii bez wpisu. Pole `fileMissing` będzie ustawiać etap 6.

Decyzje:

- Cały YouTube ma platformę `YOUTUBE_SHORTS`, bo Shorts bywają udostępniane też jako `youtu.be`. Na karcie w etapie 4 lepiej pisać „YouTube”.
- Gdy w tekście jest kilka linków, wygrywa pierwszy do znanego serwisu.
- Ponów zachowuje czas dodania i czyści wszystko z poprzedniej próby, także starą miniaturę.
- Gdy silnik po łączeniu pobiera jeszcze raz w niższej jakości, status zostaje na `PROCESSING`.
- Bez migracji baza się nie otworzy. Nie ma awaryjnego czyszczenia, bo skasowałoby Historię.

Zmiana bazy: podnieś `ClipBridgeDatabase.VERSION`, dopisz migrację do `MIGRATIONS` i zapisz w repozytorium nowy plik z `app/schemas`. Plików starszych wersji nie wolno zmieniać. `MigrationTest` otwiera bazę z każdej wersji, a CI pilnuje, że opis bazy jest aktualny.

Na telefonie: specyfikacja nie przewiduje dla tego etapu żadnego sprawdzenia, więc APK nie był instalowany.

Zostało: nic z zakresu etapu 2.

## Etap 3

Zrobione: cała ścieżka od Udostępnij do galerii. Pakiet `share` (odbiór linku, wysyłka do Signala) i `background` (kolejka, WorkManager, galeria, powiadomienia).

Jak działa:

- `ShareActivity` nie ma okna: dodaje zadanie, pokazuje „Dodano do pobrania” i znika.
- `DownloadQueue` to jedyne miejsce, które prowadzi zadania: `add`, `cancel`, `retry`. Etap 4 ma używać tych metod, a nie wołać `DownloadRepository` bezpośrednio, bo tylko kolejka zatrzymuje silnik i sprząta pliki.
- `DownloadWorker` to jedno zlecenie WorkManagera na całą kolejkę, a nie na zadanie. Wywołuje `drain()`, które prowadzi najwyżej 2 zadania naraz, aż kolejka będzie pusta. Kolejne udostępnienie dokłada następny przebieg.
- Bez internetu zadanie czeka w kolejce i samo rusza po połączeniu.
- Gdy Android odmówi usługi pierwszoplanowej (wznowienie w tle, dobowy limit 6 godzin), praca idzie dalej jako zwykłe zadanie systemowe.
- Praca zatrzymana przez system wraca do kolejki (`interrupt`), a przez użytkownika znika (`cancel`). Zapisu do galerii nie da się przerwać.
- Adres pliku w galerii trafia do bazy na początku zapisu. Zadanie w kolejce z wypełnionym `localPath` ma więc niedokończony plik, który `DownloadQueue` usuwa przed startem.
- Powiadomienia postępu powstają z bazy (`follow`), najwyżej dwa razy na sekundę. Wynik wysyła kolejka.

Decyzje:

- Przed zapisem aplikacja wpisuje do MP4 bieżącą datę (`setMp4Date`). Serwisy zostawiają tam datę publikacji, a galeria według niej sortuje, więc film nie byłby pierwszy.
- Nazwa pliku ma fragment identyfikatora zadania. Bez niego dwa filmy zapisane w tej samej sekundzie nadpisywały się w galerii (znalezione w testach na emulatorze).
- Miniatury leżą w `filesDir/thumbnails/<id>.jpg`.
- O Signalu decyduje `SendActivity` po dotknięciu przycisku. Bez Signala otwiera się systemowe menu Udostępnij, a przycisk nazywa się „Udostępnij”.
- O zgodę na powiadomienia pyta na razie `MainActivity` przy starcie. Etap 7 zastąpi to ekranem pierwszego uruchomienia.
- Dotknięcie powiadomienia otwiera aplikację, czyli na razie ekran prób.
- `ShareToGalleryTest` działa na prawdziwej bazie i galerii wersji testowej, a zastępczy jest tylko silnik (`ClipBridgeApp.testEngine`).

Sprawdzone na telefonie (Galaxy S25, Android 17, APK 0.1.15, 2026-12-23). Link wysłany przez adb do tej samej aktywności, którą otwiera menu Udostępnij, bo na telefonie nie ma TikToka:

- TikTok przy zamkniętej aplikacji: film z dźwiękiem w albumie ClipBridge po około 3 s, z datą zapisu. Na wierzchu cały czas był ekran główny.
- YouTube Shorts: zadanie Clip Bridge usunięte z listy ostatnich w trakcie pracy (poleceniem, nie gestem), pobieranie dobiegło końca.
- Anuluj w powiadomieniu: brak pliku i powiadomienia. Trafiło w odczyt informacji o filmie. Przerwanie w trakcie pobierania pliku sprawdzają testy na emulatorze.
- Wyślij na Signal otwiera w Signalu wybór odbiorcy. Na tym test się kończy, więc samo dołączenie filmu do wiadomości nie było sprawdzone.

Po próbie zmieniła się tylko nazwa pliku w galerii (fragment identyfikatora). Tę zmianę sprawdzają testy na emulatorze.

Zostało do sprawdzenia przy okazji:

- Dźwięk z Facebooka: nadal brakuje publicznego filmu, który na pewno ma dźwięk.
- Udostępnienie z prawdziwej aplikacji oraz obejrzenie filmu na telefonie (etap 5).

## Etap 4

Zrobione: ekran Historii (pakiet `history`) zamiast ekranu prób. Sekcje Pobieranie i Historia pobranych, karty, miniatury, filtr po serwisie, Anuluj, Ponów, Usuń przy nieudanym zadaniu, pusta lista, tryb jasny i ciemny.

Jak działa:

- `HistoryViewModel` dzieli wpisy z bazy na dwie sekcje (`History.of`). Anulowane zadanie znika z ekranu od razu, a z bazy po sprzątnięciu plików.
- Przyciski wywołują `DownloadQueue` w zakresie aplikacji, więc zamknięcie ekranu nie przerywa sprzątania. Nowa metoda to `removeFailed`.
- Pierwszy element listy to pusty odstęp. Lista trzyma się pierwszego widocznego elementu, więc bez niego nowe zadanie dodane na górze chowałoby się nad ekranem.
- Miniatury są zmniejszane przy odczycie, a w pamięci zostają tylko ostatnio oglądane (do 24 MB).
- Filtr dotyczy tylko pobranych i pojawia się przy co najmniej dwóch serwisach.

Decyzje:

- Kolejność według czasu dodania (`createdAt`), a na karcie jest czas zapisania (`completedAt`).
- Ikony serwisów pochodzą z Simple Icons (CC0).
- Numer wersji i ręczna aktualizacja silnika zniknęły razem z ekranem prób. Wrócą w Ustawieniach (etap 7). Automatyczna aktualizacja działa dalej.
- `MainActivity` ma `singleTop`, żeby dotknięcie powiadomienia nie otwierało drugiej Historii.
- Życzenie użytkownika z 2026-12-28: na ukończonej karcie obrazek otwiera film, a cała prawa część oryginalny post. Post otwiera się w aplikacji serwisu, a bez niej w domyślnej przeglądarce (`OpenDownload.link`). Na kartach w sekcji Pobieranie post otwiera część z nazwą serwisu i linkiem.
- Typ `perf` to wydanie bez silnika, z osobnym identyfikatorem. `SeedActivity` tworzy w nim 500 wpisów z miniaturami. CI wystawia go jako `clip-bridge-perf-<numer>`. Służy do mierzenia płynności: `adb shell dumpsys gfxinfo pl.clipbridge.app.perf`.

Sprawdzone na telefonie (Galaxy S25, Android 17, APK 0.1.21, 2026-12-28), aktualizacja z 0.1.15 zachowała Historię:

- Postęp na żywo, bez dotykania ekranu. YouTube Shorts: karta po 0,1 s, „Pobieranie 6%” po 16,7 s, „88%” pół sekundy później, gotowa karta po 18,3 s. Wcześniej silnik odczytuje informacje o filmie i pasek jest nieokreślony. Przy krótkich filmach procent widać więc tylko przez chwilę.
- Facebook z ograniczeniem wiekowym: „Nie udało się” z powodem, Ponów próbuje jeszcze raz, Usuń zdejmuje kartę.
- Anuluj podczas odczytu informacji: karta znika, w galerii nie ma nowego pliku. Przerwanie w trakcie pobierania pliku sprawdzają testy na emulatorze.
- Miniatury, filtr, tryb jasny i ciemny: poprawne. Bez awarii w logach.
- 500 wpisów (APK `perf`, 120 Hz, czyli 8,3 ms na klatkę): pierwsze przewijanie 1,5% opóźnionych klatek, następne od 0,3% do 1,1%. 95% klatek zajmuje najwyżej 7 ms, a 99% najwyżej 9 ms.
- Dotknięcia karty (APK 0.1.24): obrazek otwiera film w domyślnym odtwarzaczu. Link YouTube i X otwiera ich aplikacje, a link TikToka domyślną przeglądarkę, bo TikToka na telefonie nie ma. Z X przycisk Wstecz nie wraca do Clip Bridge, bo X uruchamia swój własny ekran.

Zostaje na później:

- Usuwanie ukończonych wpisów, karta „Plik usunięty z urządzenia” i Wyczyść wszystko (etap 6). Przycisk Ustawienia (etap 7).

### GIF-y z X (poprawka po etapie 4)

- Samsung (`SECMPEG4Extractor`) nie widzi wideo w MP4, które X robi z GIF-ów, choć plik jest poprawny i odtwarza go ffmpeg. Aplikacja zgłaszała wtedy „Pod tym linkiem nie ma filmu”. Skaner galerii też nie odczytuje takiego pliku.
- Gdy Android nie widzi wideo w pobranym pliku, silnik najpierw go przepakowuje bez utraty jakości, a gdy to nie wystarczy, konwertuje (`Conversion.repairs`). `NO_VIDEO` pojawia się dopiero, gdy zawiodą oba sposoby.
- Emulator czyta te pliki bez naprawy, więc test udaje odmowę, a prawdziwe GIF-y sprawdzamy na telefonie.
- Sprawdzone na telefonie (APK 0.1.26, 2026-12-28): `MMaxFan/status/2132743201945788846` (400x278, 4 s) i `mathsboi42/status/2132882104266469670` (480x390, 2 s) pobierają się po samym przepakowaniu, mają miniatury i oznaczenie GIF, a galeria zna ich wymiary i czas. GIF otwarty z karty odtwarza się. TikTok pobiera się jak dotąd, bez naprawy.

## Stage 5

Done: in-app film preview (package `preview`, Media3 ExoPlayer) instead of the phone's own player, Send to Signal on the card and in the preview, Open original link in the preview.

How it works:

- The picture on a card opens `PreviewActivity` with the entry id. The rest of the card still opens the post.
- The film starts playing at once. GIFs and clips up to 60 seconds loop (`Download.loops`), longer films play once.
- The player exists only while the screen is visible. After coming back or rotating the phone it resumes at the same place, and a paused film stays paused.
- Sending from the notification, the card and the preview is one function, `SignalShare.send`. Without Signal the button is called Share and opens the system menu.

Decisions:

- From the card and the preview, Signal opens without `FLAG_ACTIVITY_NEW_TASK`, so that Back returns to Clip Bridge. The notification still uses the flag.
- A GIF does not take audio focus, so it does not stop music from another app. A film does.
- The screen stays on while a film plays, but a looping clip keeps it on only for the first pass.
- In landscape the buttons are next to the film.
- When the file is no longer in the gallery, the preview says so. The "file removed" card belongs to stage 6.
- `ShareActivity` has `documentLaunchMode="always"`. A test on Android 10 once lost a third link shared right after the second. Most likely the system took it for a return to the window that was still open, because the intents differed only in extras.
- On the emulator, looping depends on the duration in the database, so the long film test uses a short file.

Left for later: Delete in the preview and on the card (stage 6).

Checked on the phone (Galaxy S25, Android 17, APK 0.2.34, 2026-12-28), updated from 0.2.33 without losing History:

- Video (TikTok, 6 s, and X, 13 s) and a GIF from X play in the preview and loop. The app's sound player is active; nobody listened to it.
- Send to Signal from the preview and from the card, for a video and a GIF, opens Signal's recipient screen. One Back returns to the preview or to History.
- Links open the X app, and the browser for TikTok. Back from X goes to the home screen, because X starts its own task.
- Found and fixed: portrait and landscape remembered the place in the film separately, so rotating started it again. The test only recreated the screen without rotating it; now it rotates.

Checked again with APK 0.2.36, after two fixes: the film continues when the phone is rotated, in both directions. On History cards the thumbnail starts level with the platform icon and has equal margins above and below (user request, 2026-12-28).
