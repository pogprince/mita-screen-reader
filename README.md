# MITA Reader · M0.4 phone test

A local Android experiment for a Samsung Galaxy S23 Ultra running Android 13 or later. This build tests the official ChatGPT Android app. On M0.3 the owner reported the long story scrolled to the end and was read without overlap. M0.4 tests more natural offline phrasing. Please use only a public sample answer.

## Updating the test build

Turn off MITA Reader under Accessibility → Installed apps. Open **MITA-Reader-M0.4.apk**, tap **Update**, then re-enable the service. The service still uses the gesture capability added in M0.2. During Scan it can swipe up a short distance inside ChatGPT when precise scroll amounts are unavailable. Keep your hands off the screen until the scan ends unless you want to cancel. An in-flight swipe can finish after cancellation.

One scroll alone cannot tell us whether the whole reply was captured. Android may expose several screens of text at once. Before tapping Listen, note the stop message and the Station line for the sample below. The two word counts show the initial sample and final total. Views counts only samples that added text. The movement count includes attempts that returned no new text. A partial result can still contain the full reply, so compare it with the actual ending. The full player and skip controls are still deferred.

## Compare the voice on M0.4

Use **Scan → Listen** on the same public story as before. Listen for odd pauses in the middle of a sentence, particularly where the phone scrolled, and for how questions and dialogue sound. Check that the ending still plays. No need to send any text or diagnostic counts.

MITA keeps the wording as written. It chooses an installed offline English voice by the engine’s quality rating, preferring the engine’s current voice and then the phone's region on ties. It cannot create a new speaking style that the engine does not support. To compare engines on Samsung, search Settings for **Text-to-speech**, find **Preferred engine**, and use **Play** to compare installed engines if available. This changes the phone-wide setting. Keep an offline English voice installed for the chosen engine. Test with Wi-Fi and mobile data off. Close the current MITA session before rescanning.

## Install and enable

1. Open **MITA-Reader-M0.4.apk** on the phone, tap **Install**, then **Open**. This is a personal debug build. Only grant the download app permission to install unknown apps if you trust the file. Revoke that permission afterwards. If security policy blocks installation, stop and report the message.
2. In Settings, search for **Text-to-speech**. Check that the preferred Samsung or Google engine has an English voice downloaded. The engine's settings usually have **Install voice data**. Test the voice with Wi-Fi and mobile data off.
3. In MITA Reader tap **Open accessibility settings** → **Installed apps** → **MITA Reader**. Read Android's warning before enabling. This powerful permission allows inspecting app windows and performing accessibility actions. Android may require a separate decision under **Settings → Apps → MITA Reader → ⋮ → Allow restricted settings** for trusted sideloaded apps. If unavailable, stop and report what the phone says.
4. A fixed **Scan** button should appear at the right. To remove it, turn off MITA Reader in the same Accessibility menu. Disable it after testing. Uninstalling also removes it.

## Check the end of a long answer

In a fresh chat, ask for this public fixture while online.

> Write 24 short paragraphs about space, each about 30 words. Start each with the word Station followed by its number from 1 through 24. Use plain text, one paragraph per station, without a summary or introduction.

1. Wait until the answer is finished. Check the numbers in the actual reply. Place **Station 8** at the top of the screen. Hide the keyboard. Use portrait, full screen, and switch on airplane mode with Wi-Fi off if the reply stays loaded.
2. Tap **Scan** once. Keep ChatGPT visible without touching it as it scrolls. **Cancel** discards the scan. Changing apps during scanning should interrupt it.
3. Look for **Stations 8–24 in order**. This diagnostic checks only the numbered labels, so listen for missing or repeated words too. A different range, gap, repeat or missing Station line is important to report. **Possible end** needs confirmation. **Partial** means MITA could not establish completion. **Close** discards the result. It expires after two minutes if idle.
4. Tap **Listen**. Check that speech begins at Station 8 and goes through 24 once each, in order, without reading the composer or controls. Press Home during speech, then lock the screen for 15 seconds. Check whether speech continues. Unlock and tap **Close** to stop early. This is a speech proof without a media notification or playback controls.
5. Tell the developer the stop message, Station line, counts, first and last stations heard, skips or repeats, unwanted controls, and whether Home and lock worked. Include Android, One UI and ChatGPT versions if possible. No private text or screen recording is needed.

## Additional M0 checks

- Repeat from midway through a long paragraph and compare the first spoken words with the first visible line. “Check clipped start” means MITA could not verify the character boundary.
- In a separate public reply, place prose around a heading, bullets, a code block, a table and a URL. Also try an existing public image and chart if available. Note which elements got a spoken omission marker and which leaked text or went unannounced. The panel reports counts for the last sample only.
- Try Cancel during a long scan. Check that new scrolls stop and no speech follows. Test switching apps during a scan separately. Disabling accessibility should remove the panel and stop the session.

## Privacy and limits

No internet, storage, microphone, screenshot, clipboard or separate overlay permission. Android supplies the accessibility overlay. MITA does not save or log captured text. Listen passes text to the selected system speech engine with a voice advertised as offline. Use a trusted engine and airplane mode for testing. The button remains visible across apps while enabled. Only tap Scan in the intended ChatGPT conversation.

Android accessibility data can be incomplete, include offscreen lines or omit visual semantics. The service cannot reliably distinguish every protected surface or conversation inside the same app. Avoid sensitive chats. A full-page jump can leave no overlap and stop collection. No OCR in M0. The Android gesture fallback is limited to the selected scroller during a scan.

## Development

Use JDK 17, Android SDK 35 and Build Tools 35.0.0. Set ANDROID_HOME or sdk.dir in local.properties. From the checkout run:

```sh
./gradlew testDebugUnitTest assembleDebug lintDebug
```

Output is `app/build/outputs/apk/debug/app-debug.apk`. See [handoff](docs/PROGRESS.md), [agent rules](AGENTS.md) and the [original specification](docs/SPEC.md). The M0 gate remains closed until the owner validates extraction on the S23 Ultra.
