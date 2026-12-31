# MITA Reader · V0.2 Preview 1

An offline Android reader for accessible on-screen text. Designed for a Samsung Galaxy S23 Ultra on Android 13 or newer (ARM64). This preview needs testing on the phone. ChatGPT's long-story test passed on the owner's phone in M0.3. The owner also reported success with the Firefox article in Player 3. Other pages, apps and voices may behave differently.

## Update or install

1. If upgrading, turn MITA Reader off under **Settings → Accessibility → Installed apps**. Download **MITA-Reader-v0.2-Preview-1.apk**. In **My Files → Downloads** tap the file and choose **Update** or **Install**, then **Open**. This is a personal debug build. Grant installation permission only to a trusted download source and revoke it afterwards.
2. In MITA Reader switch on **Read across apps** for browsers, social apps, texts and email. Leave it off for ChatGPT only. There is no list to configure.
3. Tap **Open accessibility settings → Installed apps → MITA Reader**. Read Android's warning and turn the reader on. Android may require a separate decision under **Settings → Apps → MITA Reader → ⋮ → Allow restricted settings** for trusted sideloaded apps. If device policy blocks installation or access, stop and report the message.
4. To disable the bubble, switch MITA Reader off in Accessibility. To compare voices, open MITA Reader and tap **Open voice settings**. If the shortcut is unavailable, search phone Settings for **Text-to-speech**. Under **Preferred engine**, try Samsung and Google if available. This is a phone-wide change. Download an offline English voice through the engine’s settings if needed. Try **Play** with Wi-Fi and mobile data off. Close the current reading and start another for MITA to use the selected engine. The voice in the system preview may differ from the installed offline voice MITA finds.

## Returning to Player 6

Use **MITA-Restore-Player-6.apk** only if you need to go back. Follow the same update steps and keep MITA installed. This is the original Player 6 code with a higher Android version number. Android normally blocks the old APK over an update. Once restored, wait for the next preview (version code 13 or higher) before updating again. Preview 1 cannot replace the restore build.

## Listening

- Open an article or conversation full screen. Hide the keyboard. Position the first words you want to hear near the top. Tap the round MITA House bubble. Drag it to move it. Tap **×** to dismiss the launcher.
- **Read → Read from here** starts the familiar scrolling reader.
- **Read → Select section** highlights accessible sections. Tap a green outline to choose a target. If the app only exposes individual blocks, tap an orange block or drag vertically across the middle of several orange blocks. These are visible excerpts. Choose **Listen** for a partial result. To include an earlier start, reposition the page yourself and select again.
- **Voice** requests microphone access for a short command. When listening, try “Read this response”, “Read this post”, “Read this article”, “Read this message”, “Describe this image” or “Read from here”. Tap a highlight if asked. If the phone lacks on-device US English recognition, choose **Read**. Automatic thread grouping is unavailable.
- To check a picture, select its outline. MITA uses an available source description first. On Android 14 or newer, **Check** may appear for an unlabeled picture. This lets MITA capture the current app window once and analyze the selected area locally. Use only on public test content. Expect short labels, a possible subject or an omission. Recognition can be wrong and cannot infer chart trends or diagram relationships reliably.
- Keep the source open while the app collects and scrolls. Avoid touching the page during collection. **Cancel** discards the scan. A swipe already in motion can finish. **Stop & listen** plays only the text already collected. Use it for long or endless feeds.
- At an apparent end playback starts. If the app can't establish continuity or can only read the open screen, **Listen** plays the portion collected. **Retry** starts again at the current position. Reposition the page first if needed. **Close** clears everything. An unattended partial result clears after two minutes.
- Drag the player by the title. Use previous, pause/resume, next and the slider to move by paragraph. The default is **1×**. Choose **1× / 1.25× / 1.5× / 2×**. MITA maps 1× to the original 1.25× pace and 2× to the original 2.5× pace. It remembers the last selected speed. Your voice may round or limit the actual rate. Speed changes apply to the next phrase the voice has not already prepared. This can take longer during long sentences. Pause and resume can still repeat part of a sentence.
- Tap **−** to minimize. Tap the icon or speed to expand. The center button works in either size. Tap **×** to stop and clear. Android provides media controls during playback, including while locked where supported. Audio interruptions may pause the reader. Resume manually.

For the phone tests, see the [S23 Ultra checklist](docs/DEVICE-CHECK.md).

## Privacy and limitations

The accessibility service can inspect windows and perform short upward swipes. It starts only on a tap and selects the current app and window for that scan. The cross-app switch allows ordinary launchable apps. It does not grant access to inbox databases, accounts or notification history. Browser support requires an accessible web content area. Some pages expose only part of the text or hide it. Lists, ads and controls can be mixed into a reading. Opening an individual post or email usually gives a clearer boundary. Do not rely on detection of every protected view or page change within the same window. Avoid sensitive content.

Speech preparation removes grouping brackets and skips punctuation by itself. It keeps the words inside brackets. Punctuation within prose, decimals and abbreviations can sound different on different Android voices.

The packaged app has no internet or storage permission. Microphone permission is optional. MITA uses Android’s on-device recognizer and an installed voice advertised as offline. Use trusted speech services. The accessibility service has screenshot capability. Only a confirmed image check requests a window capture. Ordinary reading uses source labels or omission markers. There is no cloud adapter, account, recording, screenshot archive or saved reading history. MITA saves speed and app-scope preferences. The app shows elapsed time and app memory for the last image check until process exit. Media metadata contains only the app name, position and rate.

## Development

Use JDK 17, Android SDK 35 and Build Tools 35.0.0. Set ANDROID_HOME or sdk.dir in local.properties. Allow Google Maven and Maven Central for the initial dependency download. From this checkout run

```sh
./gradlew -PuiTests testDebugUnitTest assembleDebug lintDebug
```

In the prepared cloud shell use the cached dependencies and writable Java home

```sh
source /workspace/scratch/activate
JAVA_TOOL_OPTIONS=-Duser.home=/workspace/scratch ./gradlew --offline -PuiTests -Pandroid.useAndroidX=true testDebugUnitTest assembleDebug lintDebug
```

The output is `app/build/outputs/apk/debug/app-debug.apk`. Android updates require the same signing key and a compatible version code. A fresh checkout on another machine normally generates a different debug key. Signing material is excluded from the source. Robolectric runs Android 15 simulations with `-PuiTests` and is test-only. Bundled ML Kit text recognition and image labeling ship in the APK.

See [progress](docs/PROGRESS.md), [agent guidelines](AGENTS.md), [V0.2 handoff](docs/SPEC-V0.2.md) and [V0.1 specification](docs/SPEC.md).
