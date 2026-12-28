# Progress

Specification: https://claude.ai/artifact/88XNDwZzTUGnCE6tkuvMHf

| Stage | Status |
|---|---|
| 0. Project and test skeleton | done 2026-12-23 |
| 1. Download engine on the phone | done 2026-12-23 |
| 2. Database and task logic | done 2026-12-23 |
| 3. From Share to the gallery | done 2026-12-23 |
| 4. History screen | done 2026-12-28 |
| 5. Preview and sending from the app | done 2026-12-28 |
| 6. Deleting and staying in sync with the gallery | done 2026-12-28 |
| 7. Settings and version 1.0 | done 2026-12-28 |

Documents are in English. Comments in the code and test messages are in Polish.

## Running the tests

- `scripts/regression.sh`: the whole suite. Needs a running emulator.
- `scripts/regression.sh bez-emulatora`: build, lint and unit tests, without an emulator.
- `scripts/regression.sh emulator`: only the emulator tests.

GitHub Actions runs both parts on every pull request, on emulators with Android 10 (API 29) and 16 (API 36). Tests never run on a connected phone. The test build has its own id, `pl.clipbridge.app.debug`.

## Signing and APK versions

- Every CI run publishes a signed `app-release.apk` as the artifact `clip-bridge-<number>`. The run number is the `versionCode`, so a newer APK updates an older one.
- The key is in the secrets `CLIPBRIDGE_KEYSTORE_BASE64` and `CLIPBRIDGE_KEYSTORE_PASSWORD`. The original is on the owner's laptop. It never goes into the repository.
- `scripts/check-signature.sh` stops CI when an APK has a different signature.
- Pull requests from forks have no access to the secrets, so their build ends with a signing error.

## Releases and updates in the app

Requested by the user on 2026-12-28, outside the stages.

To publish a new version, do two things in one pull request: raise the prefix (such as `1.0`) in `versionName` (`app/build.gradle.kts`) and add `docs/releases/<number>.md` with the changes, in plain text, because the app shows it in the question. After the merge and green tests, CI publishes the release `v<number>.<versionCode>`. A merge that does not change the number publishes nothing.

How it works:

- A release contains the APK and `wersja.json` (version, size, SHA-256, notes). The app reads `releases/latest/download/wersja.json`, because the GitHub API has a request limit. File names and fields must not change: versions that are already installed read them.
- `AppUpdates` checks the release every time the app opens and asks about a newer one. "Not now" saves its number, so the next question comes with the next release.
- Settings has a manual check, an update button (also for a declined release) and a switch for the automatic check.
- The APK goes to `cacheDir/updates`. After its checksum is verified, the system installer opens it. On the first update Android asks for permission to install from Clip Bridge.
- Only the `release` build type checks for releases by itself. Test and measurement builds have a different id.

## Stage 0

Done: an empty Compose app (Material 3, light and dark mode, wallpaper colours), tests, CI, signing.

Decisions:

- The app id is `pl.clipbridge.app`. It cannot change without uninstalling the app.
- Android 10 and newer (`minSdk` 29), `targetSdk` 37.
- Android backup is off, because History describes files on one phone.
- The code was not shrunk. Stage 7 turned that on.
- Lint treats warnings as errors, except the rules about newer library versions.
- Dependencies come first from Google's mirror of Maven Central, because Maven Central rejects some requests from CI.

Checked on the phone (Galaxy S25, Android 17):

- 2026-12-23: APK 0.1.2 from GitHub Actions installs and starts. It shows the right version, with no errors in the logs.
- 2026-12-23: APK 0.1.3 updates 0.1.2 without uninstalling. The first install date stays and the app works.

## Stage 1

Done: `DownloadEngine` (package `engine`) on youtubedl-android 0.18.1, and a temporary trial screen that History later replaced.

How the engine works:

- `yt-dlp --dump-json` lists the formats, `FormatSelector` chooses one, and a second run downloads it with `--load-info-json`. Android always checks the finished file (`MediaFiles.inspect`), because services often do not report codecs.
- Order of choice: H.264 up to 1080p (shorter side) and up to 100 MB, then a lower resolution, and conversion last. The limit is 100,000,000 bytes including audio.
- When there is no separate audio track, a format with audio wins, even at a lower resolution.
- From a post with several videos, the first one is downloaded.
- `download()` returns a folder in `noBackupFilesDir/work` and hands it to the caller. Starting the engine clears the whole `work` folder, so the file has to be moved before that.
- The yt-dlp update is our own, not the library's: once a day, with a SHA-256 checksum, and the swap happens only after running downloads end. After `SERVICE_CHANGED` or `UNKNOWN` the engine updates and retries once.
- Error codes are in `ErrorCode`.
- `ClipBridge` logs describe formats and the choice, without file addresses.

Decisions:

- Repository license: GPL-3.0, because youtubedl-android has it and the APKs are public.
- The release contains only arm64-v8a and the test build only x86_64 (the CI emulator).
- Emulator tests run the real engine on our own films from a local server, without the internet.

Checked on the phone (Galaxy S25, Android 17, APK 0.1.9, yt-dlp 2026.12.12, not signed in to any service):

| Service | Link | Result |
|---|---|---|
| TikTok | `@pokemonlife22/video/7059698374567611694` | MP4 576x1024, 6 s, 0.7 MB, with sound, took 2 s |
| Instagram | `reel/CDUMkliABpa` | MP4 720x1280, 14 s, 3.3 MB, with sound, took 4 s |
| Instagram | `reel/Chunk8-jurw` | MP4 720x1280, 5 s, 1.9 MB, the service gives no sound |
| YouTube Shorts | `shorts/BGQWPY4IigY` | MP4 608x1080, 14 s, 2.0 MB, with sound, took 11 s |
| Facebook | `reel/1195289147628387` | MP4 480x848, 10 s, 0.6 MB, no sound |
| Facebook | `reel/1388064706077874` | `LOGIN_REQUIRED` (age restriction) |
| X | `captainamerica/status/719944021058060289` | MP4 1280x720, 3 s, 0.5 MB, with sound, took 2 s |

Also checked in 0.1.6: TikTok `@leenabhushan/video/6748451240264420610` gave `GEO_BLOCKED`, and X `BAKKOOONN/status/1696256659889565950` (a GIF that needs an account) gave `NO_VIDEO`. Cancelling works, and the updates 0.1.3 → 0.1.6 → 0.1.9 went through without uninstalling.

Still to check when there is a chance:

- Sound from Facebook: the only downloaded film was silent and the service listed no audio track. It needs a public film that certainly has sound.
- Conversion was checked only on the emulator, because none of the links needed it.

## Stage 2

Done: the package `downloads` with the Room database (`clipbridge.db`), task logic (`DownloadRepository`), recognising the service (`Platform`) and the link (`findLink`), and error descriptions (`ErrorMessages.kt`).

How the task logic works:

- Only `DownloadRepository` changes the status, one instance in `ClipBridgeApp.downloads`. A transition that is not allowed returns `false` and changes nothing, for example late progress after Cancel.
- The order is `add`, `start`, `reportProgress`, `startSaving`, then `complete` or `fail`. After Cancel: `cancel`, cleaning up files, `removeCancelled`. `queued()` returns the tasks to run.
- `recover()` runs once per launch, before the first status change: interrupted tasks go back to `QUEUED` and cancelled ones disappear. It does not start downloads.
- A task interrupted in `SAVING` also goes back to the queue, so its unfinished file in the gallery has to be cleaned up.
- `retry` serves Retry and Download again. For a finished entry it works only with `fileMissing`, otherwise the file would stay in the gallery without an entry.

Decisions:

- All of YouTube has the platform `YOUTUBE_SHORTS`, because Shorts are also shared as `youtu.be`. The card says "YouTube".
- When a text has several links, the first one to a known service wins.
- Retry keeps the time of adding and clears everything else from the previous attempt, including the old thumbnail.
- When the engine downloads again in lower quality after merging, the status stays `PROCESSING`.
- The database does not open without a migration. There is no fallback that wipes it, because it would delete History.

To change the database, raise `ClipBridgeDatabase.VERSION`, add a migration and commit the new file from `app/schemas`. Files of older versions must not change. `MigrationTest` opens the database from every version, and CI makes sure the schema file is up to date.

The specification has no phone check for this stage.

## Stage 3

Done: the whole path from Share to the gallery. Packages `share` (receiving the link, sending to Signal) and `background` (queue, WorkManager, gallery, notifications).

How it works:

- `ShareActivity` has no window: it adds the task, shows "Added to downloads" and disappears.
- `DownloadQueue` is the only place that runs tasks: `add`, `cancel`, `retry`. Screens use it instead of calling `DownloadRepository` directly, because only the queue stops the engine and cleans up files.
- `DownloadWorker` is one WorkManager job for the whole queue, not one per task. It calls `drain()`, which runs at most 2 tasks at once until the queue is empty. Another share adds the next run.
- Without the internet a task waits in the queue and starts by itself after the connection is back.
- When Android refuses a foreground service (resuming in the background, the daily limit of 6 hours), the work continues as an ordinary system job.
- Work stopped by the system goes back to the queue (`interrupt`), and work stopped by the user disappears (`cancel`). Saving to the gallery cannot be interrupted.
- The address of the gallery file goes into the database at the start of saving. A queued task with a `localPath` therefore has an unfinished file, which `DownloadQueue` deletes before starting.
- Progress notifications are built from the database (`follow`), at most twice a second. The queue sends the result.

Decisions:

- Before saving, the app writes the current date into the MP4 (`setMp4Date`). Services leave the publication date there and the gallery sorts by it, so the film would not be first.
- The file name contains a part of the task id. Without it, two films saved in the same second replaced each other in the gallery (found by the emulator tests).
- Thumbnails are in `filesDir/thumbnails/<id>.jpg`.
- `SendActivity` looks for Signal after the button is tapped. Without Signal the system share menu opens and the button is called "Share".
- `ShareToGalleryTest` uses the real database and gallery of the test build. Only the engine is a stand-in (`ClipBridgeApp.testEngine`).

Checked on the phone (Galaxy S25, Android 17, APK 0.1.15, 2026-12-23). The link was sent through adb to the same activity that the Share menu opens, because the phone has no TikTok:

- TikTok with the app closed: a film with sound in the ClipBridge album after about 3 s, with the date of saving. The home screen stayed in front the whole time.
- YouTube Shorts: the Clip Bridge task was removed from recents during the work (by a command, not a gesture), and the download finished.
- Cancel in the notification: no file and no notification. It hit the moment of reading information about the film. Interrupting the file download itself is covered by the emulator tests.
- Send to Signal opens the recipient list in Signal. The test ends there, so attaching the film to a message was not checked.

Still to check when there is a chance: sound from Facebook, as above.

## Stage 4

Done: the History screen (package `history`) instead of the trial screen. Sections for tasks in progress and downloaded films, cards, thumbnails, a filter by service, Cancel, Retry, removing a failed task, the empty list, light and dark mode.

How it works:

- `HistoryViewModel` splits the entries into two sections (`History.of`). A cancelled task leaves the screen at once and the database after its files are cleaned up.
- Buttons call `DownloadQueue` in the scope of the app, so closing the screen does not interrupt the cleanup.
- The first item of the list is an empty space. The list holds on to the first visible item, so without it a new task added at the top would hide above the screen.
- Thumbnails are scaled down when read, and only recently viewed ones stay in memory (up to 24 MB).
- The filter concerns only downloaded films and appears with at least two services.

Decisions:

- The order follows the time of adding (`createdAt`), and the card shows the time of saving (`completedAt`).
- Service icons come from Simple Icons (CC0).
- `MainActivity` is `singleTop`, so that tapping a notification does not open a second History.
- Requested by the user on 2026-12-28: on a finished card the picture opens the film and the whole right part opens the original post. The post opens in the service's app, or in the default browser without it (`OpenDownload.link`). On the cards in progress, the part with the service name and the link opens the post.
- The `perf` build type is a release without the engine, with its own id. Its `SeedActivity` creates 500 entries with thumbnails. CI publishes it as `clip-bridge-perf-<number>`. It is for measuring smoothness: `adb shell dumpsys gfxinfo pl.clipbridge.app.perf`.

Checked on the phone (Galaxy S25, Android 17, APK 0.1.21, 2026-12-28), the update from 0.1.15 kept History:

- Live progress without touching the screen. YouTube Shorts: the card after 0.1 s, "Downloading 6%" after 16.7 s, "88%" half a second later, a finished card after 18.3 s. Before that the engine reads information about the film and the bar is indeterminate, so for short films the percentage shows only for a moment.
- Facebook with an age restriction: "Failed" with the reason, Retry tries again, Remove takes the card away.
- Cancel while reading information: the card disappears and there is no new file in the gallery.
- Thumbnails, filter, light and dark mode: correct. No crashes in the logs.
- 500 entries (`perf` APK, 120 Hz, or 8.3 ms per frame): 1.5% of late frames on the first scroll and 0.3% to 1.1% on the next ones. 95% of frames take at most 7 ms and 99% at most 9 ms.
- Tapping the card (APK 0.1.24): YouTube and X links open their apps, and a TikTok link opens the default browser, because the phone has no TikTok. Back from X does not return to Clip Bridge, because X starts its own screen.

### GIFs from X (fix after stage 4)

- Samsung (`SECMPEG4Extractor`) does not see the video in the MP4 that X makes from GIFs, although the file is valid and ffmpeg plays it. The app then said that there was no video under the link. The gallery scanner cannot read such a file either.
- When Android sees no video in a downloaded file, the engine first repackages it without quality loss, and converts it if that is not enough (`Conversion.repairs`). `NO_VIDEO` appears only when both fail.
- The emulator reads these files without a repair, so the test simulates a refusal, and real GIFs are checked on the phone.
- Checked on the phone (APK 0.1.26, 2026-12-28): `MMaxFan/status/2132743201945788846` (400x278, 4 s) and `mathsboi42/status/2132882104266469670` (480x390, 2 s) download after repackaging alone, have thumbnails and the GIF label, and the gallery knows their size and duration. TikTok downloads as before, without a repair.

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

## Stage 6

Done: deleting from the card, by a swipe and from the preview, Clear all, automatic deletion, noticing missing files, Download again, and the case when the system refuses consent. All of it goes through `Removal` (package `background`).

How it works:

- The file goes first, then the entry and its thumbnail. An entry whose file could not be deleted stays, so no file is left in the gallery without a trace in the app.
- Android lets an app delete its own files without asking. Files from before a reinstall belong to nobody, so `Removal` returns a `Consent` and the screen shows the system question (`DeleteFlow`). After a refusal the entry stays. Android 10 often does not allow even asking, and then the app only says that the video was not deleted.
- Automatic deletion (`AutoDeleteWorker`) runs every hour and on launch, and counts from `completedAt`. It never asks: files that need consent stay.
- While History is visible, `followGallery` compares entries with the gallery on opening and after every change in it. A file that is only hidden from the app, because it is not its owner, does not count as missing.
- Thumbnails without an entry are swept on launch.

Decisions:

- Every way of deleting a film asks first, also the swipe, because the file cannot be restored. An entry without a file is removed without a question.
- Turning on automatic deletion asks for confirmation when some films are already older than the limit.
- Clear all also removes failed tasks. Tasks in progress stay.

Checked on the phone together with stage 7, below.

## Stage 7

Done: the full Settings screen, the guide on the first launch, a new icon, a smaller APK, version 1.0 and install instructions in the [README](../README.md).

How it works:

- `AppSettings` keeps the choices in `SharedPreferences`. The specification named DataStore, but four simple values do not need another library.
- With mobile data off, `DownloadWorker` requires an unmetered network. Changing the switch reschedules running work.
- Texts are in `values` (English) and `values-pl` (Polish). `LocalizedActivity` and `Context.localized()` apply the language chosen in the app, regardless of the phone's language, also to notifications.
- The database no longer stores error messages, only codes (version 2), so old errors follow the chosen language too.
- The guide (package `guide`) shows on a fresh install only. `MainActivity.wasUpdated()` recognises an update by the install dates. Settings can open it again.
- R8 shrinks the code and resources. The engine's libraries are kept whole in `proguard-rules.pro`, because they use reflection. The APK went from 84 MB to 58 MB, and most of what is left is the engine.

Requested by the user on 2026-12-28:

- Language choice in Settings, English by default.
- Appearance in Settings: light, dark or same as the phone (default). `LocalizedActivity` puts it into the screen configuration, like the language.
- The guide: four screens with X as the example. Its pictures are drawn in Compose, not screenshots, so they follow the language and dark mode and contain nobody's posts.
- Opening the app clears result notifications and with them the count on the icon. Progress notifications do not add to the count.
- The plus in the top left corner of History downloads a pasted link. It accepts a link without `https://` too (`findTypedLink`).

Checked on the phone (Galaxy S25, Android 17, APK 1.0.38, 2026-12-28), updated from 0.2.36 with all 25 entries and files kept:

- All five services and a GIF from X download with the shrunk build. No crashes.
- Deleting with the button, a swipe and from the preview, Cancel, and Download again after the file was deleted outside the app. The system asked nothing. Clear all was opened and cancelled, because the phone holds the user's own films.
- Language in Settings, History and notifications. The guide from Settings, and on first launch in the `perf` build. Settings survive a restart. "After 24 hours" warned about 17 older films and was cancelled.
- The count: opening the app clears results and leaves progress. The plus: a wrong link, a link without `https://` and Paste.
- Light and dark mode and font size 1.3, without cut texts. The preview, rotation and Signal's recipient screen.
- Found and fixed after the check: a card did not notice at once that its file had been deleted outside the app. History now follows the gallery. An emulator test covers it.

Still to check when there is a chance: waiting for Wi-Fi with mobile data off, because the phone was on Wi-Fi the whole time.
