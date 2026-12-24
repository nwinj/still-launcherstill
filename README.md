# Still

A black-and-white Android launcher with a short list of apps, a clock and optional focus sessions. Android 9 or later. Inspired by the Light Phone and developed independently.

![Still home screen, saved setups, running session and clock cover rendered with simulated data](docs/preview.png)

## Install Still 1.6

1. Open **Releases** on this repository. Under **Assets** for **v1.6**, choose **Still-1.6.apk**. The source ZIP is for developers.
2. Check the download against the [SHA-256 checksum](Still-1.6.apk.sha256) and install the APK using Android's package installer. Keep Android's security checks enabled.
3. Open Still. You can try it without changing your default launcher. Timed sessions require choosing Still as your Home app.

**Try it first** with a short untimed session. Tap the hourglass, choose **Use without a timer**, pick up to ten apps and start. Tap the bottom-left exit arrow to end. To change your Home app later, use Android Settings → Apps → Default apps → Home app.

## How it works

- Search all launchable apps outside sessions. During a session, search is limited to your personal selection.
- Save named setups with different apps, tools, durations and optional short-video filters.
- Timed sessions hold your choices fixed in Still and include three breaks of up to five minutes each.
- Both modes return to Still's regular home screen. Android controls device security, the real lock screen and display-wide grayscale.

Still is a personal focus tool. Other Android entry points, including notifications and Recents, may still open apps. Short-video detection depends on app versions and interface labels.

## Privacy and development

Still 1.6 requests no Internet permission and includes no analytics. Short-video filtering requires optional, sensitive Android Accessibility access. Read [Privacy](PRIVACY.md) before enabling it.

[User guide](docs/GUIDE.md) · [Build and contribute](CONTRIBUTING.md) · [Security and verification](SECURITY.md)

The automated tests use simulated apps and Android environments. Device-specific behavior still needs feedback from physical phones.
