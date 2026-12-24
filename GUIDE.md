# Still 1.7

A text-only Android home screen inspired by Light Phone III. Independent project. Android 9 or later.

## Get started

1. Install Still-1.7.apk on your Android phone and open Still once from your current launcher.
2. The first time you open Still, choose **Set as default Home** and confirm in Android, or choose **Not now**. Android 9 and some phones open the system Home app list instead. If Still is already your default, the prompt is skipped. To change this later, tap the sliders on Home and select **Set as home app** or **Change home app**.
3. In **Tools**, tap to hide or show shortcuts. Phone stays first. Re-enable an item to move it to the end of the tools.
4. In **My apps**, pick up to ten installed apps. Choices save immediately. Use the back arrow to return. During a session, Phone is pinned first, followed by your selected apps, then your optional tools. Still adjusts the number of rows to fit the screen.
5. Swipe up or left for the next page and down or right for the previous one. Tapping the dots also turns the page.

## Finding an app

Tap the magnifying glass at the top right of Home. Outside a session, **All apps** lists launchable apps alphabetically. Scroll or type part of a name. Search ignores case and accents, so “cafe” finds “Café”. Tap the × to clear the query. Search and My apps keep the query when the phone rotates. Tap an app to open it without changing your personal shortcuts.

During either kind of session, search shows only personal apps selected for that session. Selected tools stay on Home. A timed parachute temporarily opens the full app list. Hiding an app from Still does not uninstall it or block access through Android itself.

## Block apps opened outside Still

1. Set Still as your default Home app. During timed or untimed setup, choose **My apps** and check **Tools**. Tools also allow their associated provider apps. For example, if Music opens Spotify, that app may be available even if it is absent from My apps.
2. Tap **Block other apps → Open Accessibility settings**. If you agree to Android’s screen access and navigation permission, enable **Still • App blocking** under Installed apps or Downloaded apps. This is separate from **Still • Short videos**.
3. Return to Still, check that **App blocking is on**, tap **Back to session**, and start. You can also enable this from Settings or by tapping a running timer. While enabled, the service applies to both session modes and recalled setups. It needs no Internet or Usage Access permission.
4. Try opening an unselected app from Recents or a sidebar. When that app takes focus, Still checks its package identifier and presses Home. This may briefly show the app. Android can still show its task preview. The service neither force-stops the app nor hides its notifications.
5. During a parachute break the check pauses. When the break ends, Still rechecks the foreground app if session time remains. Exit or expiry stops the checks. To revoke the grant, disable **Still • App blocking** in Android Accessibility.

**Use launcher only** dismisses the setup prompt and remembers your choice. With the service off, menus are filtered but Android can still open apps directly. If the service disconnects, look for the Off status under Block other apps. If Android restricts this permission, the launcher still works without it.

**Limits** include floating and split-screen windows, picture-in-picture, work profiles, non-launchable packages, apps without accessible windows and device-specific sidebars. Some may stay visible or usable. System navigation, Android Settings, lock screens, the phone dialer and emergency access are intended to stay available. This feature is a focus aid and cannot guarantee a device-wide lock.

## Saved setups

1. From the hourglass, choose a duration or **Use without a timer**. Choose your apps, tools and short-video filters. As in earlier versions, editing the regular selection changes your usual shortcuts immediately.
2. On the review screen, tap **Save setup**, enter a name like “Study”, then tap **Save**. Saving takes a snapshot and returns to review. Starting a session is always a separate step.
3. To use a saved setup later, open **Session timer → Saved setups** outside a session. Choose a name to review your choices. The saved list appears after you save your first setup. If an app is missing, open **My apps** to remove it.
4. Make any changes for this session, then tap **Start session** or **Start without a timer**. Still restores your regular selection on exit or expiry. You can also cancel the review without changing your regular choices.
5. To keep your edits, tap **Save setup** before starting. Enter a new name to save a copy or confirm **Replace** to update an existing setup. To remove a saved setup, open it and choose **Delete setup**, then confirm.

Setups stay on the device. They contain the duration or untimed mode, ordered app and tool lists, and selected video feeds. Each new timed session gets three fresh parachutes. A setup cannot change Android permissions, the default launcher or the system grayscale setting. Saved setups are unavailable during a session.

## Grayscale for all apps

Still has a black-and-white home screen. Android controls the display filter for other apps. This one-time setup works on supported phones and Android Studio virtual devices.

1. Tap the sliders on Still’s home screen, then **Grayscale for all apps → Open color correction**. The same option is available before pressing **Start session** on the review screen.
2. Select **Grayscale** and turn on **Use color correction**. If Android opens Accessibility instead, choose **Color and motion → Color correction**. On other devices, search Android settings for **Grayscale** or **Bedtime mode**.
3. Press Back to return to Still. Open a color photo or another app to check the display. On supported devices Still shows the Android color correction status. Other filters such as Bedtime mode may be active without changing this status.

Android keeps the filter on across apps and after the timer ends. To restore colors, turn off **Use color correction** in the same place. If you already rely on another color correction, changing to Grayscale replaces that correction. This affects the display only. Original files stay unchanged and screenshots may retain color. No new permissions or video-blocker access are needed.

## Sessions

**Use without a timer** opens a setup screen from Get started or the hourglass. Choose **My apps** for up to ten personal shortcuts, **Tools** for essentials and **Block short videos** for the feeds you want to limit. You can also open Android’s grayscale setup. Tap **Done** to return to the review after editing a list. Tap **Start without a timer**. The bottom-left exit arrow ends the untimed session immediately. Still stays open, the hourglass returns, short-video filtering stops and you can search all apps again. In a running untimed session, **Settings → My apps** and **Tools** show only your picks. Tap an item to remove it. To add new items, exit the session first. You can change the short-video filter under **Settings → Untimed setup** or turn it off with **Settings → Stop video blocking**.

**Timed use** requires Still as the default Home app. Tap the hourglass, choose a preset or enter hours and minutes under **Custom time**, then tap **Next**. Either input can be left blank. Still remembers custom input while you review your selection or rotate the device. Check the expected finish time and selected apps, then tap **Start session**. The finish time follows the Android 12 or 24-hour setting and includes the date for sessions ending on another day. Tap the running countdown to check it again.

**During a timed session** the countdown replaces the hourglass and a parachute replaces Settings. Still disables early exit, timer changes and changes to tools and personal apps. The countdown includes sleep and time spent in other apps. The session and number of used parachutes persist when Still restarts.

**Parachutes** give you three breaks per timed session. Tap the parachute, then **Use a parachute → Start break**. A searchable list of installed apps opens for five minutes, or until the session ends if sooner. Your session continues counting down. Press Home to see the list again during a break. Tap **End break** to return early. Unused minutes are forfeited and breaks cannot overlap. The fourth break is unavailable. Your selected apps stay fixed throughout.

**Android limits** apply. Still controls its own screens. It cannot block Android system settings, Recents or notifications, force-close another app, or stop you from changing launchers in Android. With app blocking off, the limited menu returns when you go Home. Rebooting ends an active break. Still uses elapsed time while the phone is running and the saved end date to resume the session after reboot.

**When time runs out**, Still returns to its regular home screen. If another app is open it stays open, and the regular Still screen appears when you next go Home. The lock screen stays locked. Session expiry does not switch your Home app.

**Settings → Leave Still** is a separate action for returning to the previous launcher. To change launchers permanently, use Android **Settings → Apps → Default apps → Home app**. Names vary by phone.

## Optional short-video blocking

1. Tap the hourglass and choose **Use without a timer** or a duration. Tap **Block short videos** in setup.
2. Choose apps one at a time, or tap **Select all**. The list includes Instagram Reels, YouTube Shorts, Facebook Reels, Reddit Watch and video feeds, and Snapchat Spotlight. These choices are independent of your personal shortcuts.
3. Read the access notice. If you agree, tap **Open Accessibility settings** and enable **Still • Short videos** in Android. This grants sensitive access to screen content and navigation. Android may restrict this permission on some installations. If it is unavailable, choose **Continue without blocking** to clear the selection and use a normal session.
4. Return to Still, tap **Done**, review the choices and start your session. To turn the feature off for a later session, deselect the apps before starting. You can disable the Accessibility service at any time in Android settings.

Still remembers choices for the next session. A timed session locks those choices, keeps blocking through parachute breaks and stops filtering at expiry. Untimed filtering starts only when you confirm setup. It continues across app restarts, even if you open another launcher. Use the bottom-left exit arrow to end the session, or stop the filter separately in Still settings. The Android Accessibility switch can remain on while filtering is inactive.

Still uses Android Accessibility to recognize a short-video screen and press Back. A video may appear briefly. The service checks the chosen apps’ interface elements locally and does not take screenshots or save or send screen contents. It skips password and editable fields. There is no account or network connection.

This is best-effort detection in the five standard Android apps. Interface changes, localization or missing accessibility labels may cause misses or false matches. Inline video previews, websites, Lite editions, clones and other apps are outside the intended scope. The filter cannot run if Android disables or disconnects the service.

## Clock and lock screen

Tap the center circle on Home to view the full-screen cover. The only visible elements are the battery, live time and date. Tap anywhere or swipe up to return or request Android unlock. Previewing the clock does not lock the device. Use the power button to lock your phone.

When the display turns off on Still’s home page, Still tries to show the clock on wake. Android controls whether it appears above the system lock screen. Android handles the PIN, fingerprint, emergency access and notifications. The regular lock screen can appear first, especially after restarting, while other apps are open, or on devices that restrict lock screen activities.

Under **Settings → Lock screen**, you can turn off the cover or choose to apply a solid black lock screen wallpaper. Wallpaper replacement requires confirmation and persists until you change it manually. Leave the wallpaper unchanged if you want your current one back automatically.

## Tools and privacy

The launcher and clock are black and white. System screens, keyboards and other apps retain their own designs. Use the Android color correction instructions above to display other apps in grayscale. The optional app blocker also checks the active app during sessions.

Notes are stored locally in Still. Rotating the phone restores the current note and cursor position. Uninstalling clears notes and saved setups. Other tools open compatible apps or system screens. Phone and Messages are separate Android shortcuts. Directory opens a nearby search in a maps app. Podcasts, Weather, Authenticator and Rideshare recognize selected providers. These shortcuts require compatible installed apps. You can hide unused tools and add an unrecognized provider through My apps.

Still has no internet permission, analytics or device administrator. Its two Accessibility services are optional and independent. It queries apps with launcher and home activities. The alarm permission supports clock shortcuts. The wallpaper permission is used only for the optional wallpaper change.

## Build and check

Open this folder in Android Studio with Java 17 or 21, Android SDK 35 and build tools 35.0.0. Run `./gradlew assembleDebug testDebugUnitTest lintDebug` or use gradlew.bat on Windows. The Gradle wrapper and test dependencies download on first build. The debug APK is in app/build/outputs/apk/debug. The release signing key is excluded. A differently signed build cannot update this APK in place.

The Robolectric tests exercise Android 9, 14 and 15. Render tests use simulated battery and app data. They write screens to app/build/screens. The short-video tests use simulated interface nodes and a simulated Android service connection. Real feed detection, wake, unlock, installed app handling and launcher switching still need a physical phone check.

## Design references

- [Light Phone III toolbox demo](https://assets.thelightphone.com/images/02.ToolboxAnimation.gif)
- [Light’s official list of tools](https://support.thelightphone.com/hc/en-us/articles/360031128671-Tool-Availability-Status)
- [Toolbox menu](https://support.thelightphone.com/hc/en-us/articles/360039578512-Toolbox-Menu)
- [Lock screen reference](https://support.thelightphone.com/hc/article_attachments/360035330852)
