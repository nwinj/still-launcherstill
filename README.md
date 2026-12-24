# Still

A black-and-white Android launcher with a short list of apps, a clock and optional focus sessions. Android 9 or later. Inspired by the Light Phone and developed independently.

![Still home screen, saved setups, running session and clock cover rendered with simulated data](docs/preview.png)

## Install Still 1.7

1. Open **Releases** on this repository. Under **Assets** for **v1.7**, choose **Still-1.7.apk**. The source ZIP is for developers.
2. Check the download against the [SHA-256 checksum](Still-1.7.apk.sha256) and install the APK using Android's package installer. Keep Android's security checks enabled.
3. Open Still. You can try it without changing your default launcher. Timed sessions require choosing Still as your Home app.

**Try it first** with a short untimed session. Tap the hourglass, choose **Use without a timer**, pick up to ten apps and start. Tap the bottom-left exit arrow to end. To change your Home app later, use Android Settings → Apps → Default apps → Home app.

## Blocking apps opened through Recents and sidebars

Choose **Block other apps → Open Accessibility settings** during session setup, enable **Still • App blocking** and check the On status in Still. Use Still as your default Home app. This optional service checks which app takes focus and presses Home for unselected launchable apps. It pauses during breaks. Android can still display task previews and some floating windows. Choose **Use launcher only** to keep menu filtering without the new service.

![App blocking setup and session status](docs/app-blocking.png)

## How it works

- Search all launchable apps outside sessions. During a session, search is limited to your personal selection.
- Save named setups with different apps, tools, durations and optional short-video filters.
- Timed sessions hold your choices fixed in Still and include three breaks of up to five minutes each.
- Both modes return to Still's regular home screen. Android controls device security, the real lock screen and display-wide grayscale.

Still is a personal focus tool. Without the optional blocker, apps remain accessible through Recents, notifications and sidebars. Some selected tools allow their provider apps. System navigation and essential Android services remain accessible. Short-video detection depends on app versions and interface labels.

## Privacy and development

Still 1.7 requests no Internet permission and includes no analytics. App blocking and short-video filtering use separate, optional Android Accessibility services with sensitive permissions. Read [Privacy](PRIVACY.md) before enabling it.

[User guide](docs/GUIDE.md) · [Build and contribute](CONTRIBUTING.md) · [Security and verification](SECURITY.md)

The automated tests use simulated apps and Android environments. Device-specific behavior still needs feedback from physical phones.
