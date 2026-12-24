# Contributing to Still

Feedback, device testing and focused pull requests are welcome. Keep the interface quiet, monochrome and usable with large text. Explain permission or storage changes before implementing them.

## Report an issue

Include the Still version, Android version, phone model, session mode, steps, expected behavior and actual behavior. Use dummy data and redact screenshots. Keep security-sensitive reports private as described in [Security](SECURITY.md).

## Build and test

1. Fork the repository and clone your fork. Create a branch for one change.
2. Open the project root in Android Studio. Use JDK 17, Android SDK 35 and Build Tools 35.0.0. The first build downloads Gradle and dependencies. This developer tooling requires network access.
3. Run the commands below from the project root. On Windows use `gradlew.bat` in place of `sh gradlew`.

```sh
sh gradlew assembleDebug
sh gradlew testDebugUnitTest lintDebug
```

The debug APK is in `app/build/outputs/apk/debug/`. Use an emulator or a separate test device. Debug builds use a different signing certificate and cannot update the signed release in place. Uninstalling the release erases local data.

## Submit a change

- Add a regression test if practical and describe which checks you ran.
- For UI changes include a screenshot with simulated data. Check a small screen and a large screen.
- For session changes check exit, expiry, rotation, app selection and break limits. For filter changes test ordinary screens as well as video viewers without capturing anyone's private content.
- Push your branch to your fork and open a pull request against the default branch. Do not include private keys, credentials, APKs or build directories.

Check the repository license before submitting code. The Gradle wrapper is covered by its own license and notices under `gradle/wrapper/`.
