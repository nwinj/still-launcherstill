# Still 1.7 privacy

This describes the signed Android app identified in [Security](SECURITY.md). Other builds, forks, Android services and apps have their own behavior.

## What stays on the phone

Still stores notes, app and tool selections, saved setups, selected video feeds, timer and break state, the previous Home app identifier and display preferences in Android's app-private SharedPreferences. The app does not add separate encryption to those files. Avoid storing passwords or other secrets in notes.

Still queries Android for launchable apps and Home apps, reads the clock and battery level and checks relevant Android settings. Search matches app labels locally. Android can retain temporary UI state such as a search query when recreating a screen. Still has no account, analytics SDK, ad SDK or remote crash reporter. It requests no Internet permission. The reviewed code has no upload path for these records.

The manifest disables Android backup and the data extraction rules exclude shared preferences from cloud backup and device transfer. System and manufacturer behavior can vary. Clear Still's storage in Android Settings or uninstall it to remove its app-private data, including notes. System settings such as wallpaper and grayscale may persist.

## Optional app blocking

**Still • App blocking** is a separate service from the video filter. Android grants it sensitive access to screen content and global navigation. While a session runs, this service receives window change events. Outside breaks it checks the active window’s package identifier locally and can press Home when an unselected launchable app takes focus. It does not traverse text, take screenshots, save app usage history or send data. It checks local information about app handlers, launchers, the dialer, the keyboard and the lock state to avoid interfering with essential functions.

You can use Still without enabling this access. Still remembers if you choose launcher-only mode. During breaks it skips foreground checks. Ending the session stops checking, while Android may keep the permission enabled. Turn it off in Android Settings → Accessibility → Still • App blocking at any time.

## Optional short-video filtering

Leave **Still • Short videos** disabled in Android Accessibility if you do not want Still to have screen access. The rest of the launcher works without this service.

Android grants powerful access to interface content and navigation. During a session the service requests events for chosen supported apps and checks the active window locally. It checks package names, interface labels, view identifiers and selection state, skips password and editable fields in its traversal and can press Back when it recognizes a short-video viewer. It can see sensitive interface content. The reviewed code takes no screenshots and does not log, save or transmit that content.

Filtering continues during parachute breaks. Ending the session stops filtering. The Android Accessibility grant can remain enabled until you turn it off in Android Settings → Accessibility → Still • Short videos. App updates and different languages may cause missed detections or unintended Back actions.

## What other software can see

Opening a shortcut hands an action to Android or another app. For example, Directory asks a map app for a nearby search. That app may use its own location permission and network connection. Your keyboard, voice input, Android diagnostics and other services can process information according to their own settings. Still cannot guarantee that no data ever leaves the device.

The alarm permission supports clock shortcuts. The wallpaper permission is used for a user-confirmed lock wallpaper change. Android handles default Home selection and device unlock.

## Inspect the implementation

- [Permissions and components](app/src/main/AndroidManifest.xml) and [backup rules](app/src/main/res/xml/backup_rules.xml)
- [Local preferences](app/src/main/java/dev/still/home/Preferences.java) and [notes and app screens](app/src/main/java/dev/still/home/MainActivity.java)
- [Shortcut actions](app/src/main/java/dev/still/home/Toolbox.java) and [optional Accessibility service](app/src/main/java/dev/still/home/ShortVideoService.java)

- [App blocking service](app/src/main/java/dev/still/home/AppBlockService.java) and [accessibility configuration](app/src/main/res/xml/app_block_service.xml)
