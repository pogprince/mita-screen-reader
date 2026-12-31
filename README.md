# MITA Reader · Player 6

An offline Android reader for accessible on-screen text. Designed for a Samsung Galaxy S23 Ultra on Android 13 or newer. ChatGPT's long-story test passed on the owner's phone in M0.3. The owner also reported success with the Firefox article in Player 3. Other pages, apps and voices may behave differently.

## Update or install

1. If upgrading, turn MITA Reader off under **Settings → Accessibility → Installed apps**. Download **MITA-Reader-Player-6.apk**. In **My Files → Downloads** tap the file and choose **Update** or **Install**, then **Open**. This is a personal debug build. Grant installation permission only to a trusted download source and revoke it afterwards.
2. In MITA Reader switch on **Read across apps** for browsers, social apps, texts and email. Leave it off for ChatGPT only. There is no list to configure.
3. Tap **Open accessibility settings → Installed apps → MITA Reader**. Read Android's warning and turn the reader on. Android may require a separate decision under **Settings → Apps → MITA Reader → ⋮ → Allow restricted settings** for trusted sideloaded apps. If device policy blocks installation or access, stop and report the message.
4. To disable the bubble, switch MITA Reader off in Accessibility. To compare voices, open MITA Reader and tap **Open voice settings**. If the shortcut is unavailable, search phone Settings for **Text-to-speech**. Under **Preferred engine**, try Samsung and Google if available. This is a phone-wide change. Download an offline English voice through the engine’s settings if needed. Try **Play** with Wi-Fi and mobile data off. Close the current reading and start another for MITA to use the selected engine. The voice in the system preview may differ from the installed offline voice MITA finds.

## Listening

- Open an article or conversation full screen. Hide the keyboard. Position the first words you want to hear near the top. Tap the round MITA House bubble. Drag it to move it.
- Keep the source open while the app collects and scrolls. Avoid touching the page during collection. **Cancel** discards the scan. A swipe already in motion can finish. **Stop & listen** plays only the text already collected. Use it for long or endless feeds.
- At an apparent end playback starts. If the app can't establish continuity or can only read the open screen, **Listen** plays the portion collected. **Retry** starts again at the current position. Reposition the page first if needed. **Close** clears everything. An unattended partial result clears after two minutes.
- Drag the player by the title. Use previous, pause/resume, next and the slider to move by paragraph. The default is **1×**. Choose **1× / 1.25× / 1.5× / 2×**. Player 6 maps 1× to the original 1.25× pace and 2× to the original 2.5× pace. It keeps the last selected button from Player 5. Your voice may round or limit the actual rate. Speed changes apply to the next phrase the voice has not already prepared. This can take longer during long sentences. Pause and resume can still repeat part of a sentence.
- Tap **−** to minimize. Tap the icon or speed to expand. The center button works in either size. Tap **×** to stop and clear. Android provides media controls during playback, including while locked where supported. Audio interruptions may pause the reader. Resume manually.

## What to try on the phone

1. Try the same passage that sounded scrambled. Listen for the words on either side of a link or parentheses and check that they play once, in order. A short example is “Open the guide (including the last step). Then close it.” You should hear “including the last step” and a pause before “Then”, without the names of punctuation marks. A speed change should keep the reading moving forward.
2. For a Firefox check, start at the top of [the Google Help article](https://support.google.com/android/answer/12623953). Check that it still reads through the final instructions without skipping or repeating text.

Next, try a long public Chrome article. Check the first and last phrases and watch for duplicated text. Pause, move the slider, change speed, minimize, switch apps, lock and unlock, then close. Repeat the previously successful ChatGPT story. On a feed try **Stop & listen** after two scrolls. Check that **Cancel** leaves no audio and that an app switch during collection never adds another app's text.

Try the same steps on public or synthetic examples in Firefox, Claude, X, Reddit, Facebook or Marketplace, Messenger, Messages, Gmail and Outlook/Hotmail. For private apps use a harmless test message. Report only the app name and what happened. No private text or screen recording is needed.

## Privacy and limitations

The accessibility service can inspect windows and perform short upward swipes. It starts only on a tap and selects the current app and window for that scan. The cross-app switch allows ordinary launchable apps. It does not grant access to inbox databases, accounts or notification history. Browser support requires an accessible web content area. Some pages expose only part of the text or hide it. Lists, ads and controls can be mixed into a reading. Opening an individual post or email usually gives a clearer boundary. Do not rely on detection of every protected view or page change within the same window. Avoid sensitive content.

Speech preparation removes grouping brackets and skips punctuation by itself. It keeps the words inside brackets. Punctuation within prose, decimals and abbreviations can sound different on different Android voices.

No internet, microphone, storage, contact, SMS or screenshot permission. Only the app-scope and speed preferences are saved. The media service keeps text in memory and passes it to an installed voice advertised as offline. Use a trusted speech engine. Media metadata contains only the app name, position and rate. Closing, revoking access or finishing clears the session. No OCR or cloud speech in this build.

## Development

Use JDK 17, Android SDK 35 and Build Tools 35.0.0. Set ANDROID_HOME or sdk.dir in local.properties. In the prepared cloud shell run `source /workspace/scratch/activate` first. From the checkout run:

```sh
./gradlew testDebugUnitTest assembleDebug lintDebug
```

The signed debug build is `app/build/outputs/apk/debug/app-debug.apk`. See [handoff](docs/PROGRESS.md), [agent rules](AGENTS.md) and the [original specification](docs/SPEC.md).

Optional Android 15 interface simulations use `./gradlew -PuiTests -Pandroid.useAndroidX=true testDebugUnitTest`. These test-only libraries do not ship in the APK. Use the writable Java home described in the handoff in the prepared cloud environment.
