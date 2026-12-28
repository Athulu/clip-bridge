# Clip Bridge

A private Android app. Share a link from X, Instagram, TikTok, YouTube Shorts or Facebook, and the video lands in your gallery, ready to attach in Signal. Everything happens on the phone. There is no server and no account.

| History | Settings |
|---|---|
| <img src="docs/images/history.png" width="260" alt="History with one download in progress and three finished videos"> | <img src="docs/images/settings.png" width="260" alt="Settings with language, appearance, mobile data and automatic deletion"> |

## Install

You need Android 10 or newer and an arm64 phone, which is nearly every phone sold in recent years.

1. On the phone, open the [latest release](https://github.com/Athulu/clip-bridge/releases/latest) and download the `clip-bridge-….apk` file.
2. Open the downloaded file. Android asks you to allow installing apps from your browser. Allow it and go back.
3. Tap **Install**, then open the app. A short guide shows how to use it.

Google Play Protect may warn about the app or offer to scan it, because it does not come from Google Play. Download it only from this repository, and leave Play Protect turned on.

## Use

The example shows X. Instagram, TikTok, YouTube and Facebook work the same way.

| 1. Tap **Share** under a video | 2. Tap **Share via…** in the bottom row | 3. Pick **Clip Bridge** | 4. Watch the notifications |
|---|---|---|---|
| <img src="docs/images/guide-1-share.png" width="190" alt="The Share button under a post in X"> | <img src="docs/images/guide-2-share-via.png" width="190" alt="Share via, the first round button at the bottom of the share menu in X"> | <img src="docs/images/guide-3-pick-app.png" width="190" alt="Clip Bridge in the row of apps in the system share menu"> | <img src="docs/images/guide-4-notifications.png" width="190" alt="Notifications: downloading, then a finished video with Send to Signal"> |

The finished video is in the ClipBridge album in your gallery. Tap **Send to Signal** in the notification or in the app and choose who gets it.

In the app you can also:

- **Paste a link:** tap the plus in the top left corner, paste the link and tap **Download**.
- **Watch a video:** tap its picture. Tap the rest of the card to open the original post.
- **Delete a video:** tap **Delete** or swipe the card. The trash icon at the top clears the whole history.
- **Change settings:** the gear at the top has the language, light or dark look, mobile data, automatic deletion, updates and this guide.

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
