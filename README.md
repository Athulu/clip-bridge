# Clip Bridge

A private Android app. Share a link from X, Instagram, TikTok, YouTube Shorts or Facebook, and the video lands in your gallery, ready to attach in Signal. Everything happens on the phone. There is no server and no account.

## Install

You need Android 10 or newer and an arm64 phone, which is nearly every phone sold in recent years.

1. On the phone, open the [latest release](https://github.com/Athulu/clip-bridge/releases/latest) and download the `clip-bridge-….apk` file.
2. Open the downloaded file. Android asks you to allow installing apps from your browser. Allow it and go back.
3. Tap **Install**, then open the app. A short guide shows how to use it.

Google Play Protect may warn about the app or offer to scan it, because it does not come from Google Play. Download it only from this repository, and leave Play Protect turned on.

## Use

1. In X or another supported app, tap **Share** under a video, then **Share via**, and choose **Clip Bridge**.
2. The download shows in your notifications. When it is done, the video is in the ClipBridge album in your gallery.
3. Tap **Send to Signal** in the notification or in the app and choose who gets it.

Only public posts work. The app never signs in to any service.

## Updates

The app tells you about new releases when you open it. If you decline, it stays quiet until the next one. In Settings you can update at any time or turn the check off.

If you install a new APK by hand, install it over the old one. Uninstalling the app deletes its history. The videos stay in the gallery.

## Languages

English by default, Polish in Settings.

## Development

Status, decisions, tests and signing are described in [docs/PROGRESS.md](docs/PROGRESS.md).

## License

GPL-3.0, see [LICENSE](LICENSE). It follows from using [youtubedl-android](https://github.com/yausername/youtubedl-android), which has the same license.
