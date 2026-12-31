# MITA Reader handoff

## Current status

**V0.2 Preview 1 is ready for the first S23 Ultra check.** See [V0.2 milestones](#v02--contextual--vision-reader) and [phone checklist](DEVICE-CHECK.md). The new modes are experimental. No V0.2 results from the phone yet. Earlier release notes below are historical.

## Original V0.1 plan

1. **M0 in progress** — inspect the real ChatGPT accessibility tree on demand, prove viewport start, bounded scroll and continuity on repeated samples, evaluate exclusion of visuals and code, and test installed speech across app switch and lock. Compare a known long answer on the owner's Samsung Galaxy S23 Ultra. Stop for the owner's results. If unreliable, diagnose accessible bounds/semantics and revisit feasibility before expanding scope.
2. M1 after validation — production extraction contract, direct versus scrolling strategy, normalization, cancellation, omissions and completion states (A02–A06).
3. M2 — offline playback cursor, transport, rate persistence, focus and media session (A07–A08).
4. M3 — production accessible overlay states, drag, collapse, opacity, permission UX (A01, A09).
5. M4 — permitted local OCR fallback, failure and privacy checks, cross-app smoke tests and delivery (A10–A13, rerun all).

## Baseline

Started at b978b51 with only README.md. Saved the supplied V0.1 spec unchanged. No device observations yet. API versions are provisional until the phone's Android, One UI, ChatGPT and speech engine versions are known. No attached Android device or KVM in this cloud workspace.

## Android build baseline

- Wrapper 8.11.1 (SHA-256 pinned), Android Gradle plugin 8.9.2, Kotlin 2.1.20, JDK 17, Android 35 and Build Tools 35.0.0. Minimum Android 13 (API 33) matches the launch OS of the S23 Ultra. Native framework views and services, no runtime library beyond Kotlin. JUnit 4.13.2 is test-only.
- Cloud shell: from /workspace/mita-screen-reader run `source /workspace/scratch/activate` then `./gradlew testDebugUnitTest assembleDebug`. First Android packaging succeeded. Device behavior remains unverified.

## M0 test build 0.1-m0 (version code 1) — waiting on phone

Implemented the feasibility probe only. Do not open M1 yet. See [the exact phone procedure and public fixtures](../README.md). No physical-device acceptance test is marked passed.

- MainActivity explains consent. ReaderService presents a fixed accessibility panel while enabled, never starts sampling from an event, and invalidates old worker callbacks on cancel/unbind. Review expires in 120 seconds. Only counts and state appear on the panel. Listen is explicit for diagnosis.
- WindowProbe resolves a focused active application window and checks the ChatGPT package and window ID. It excludes visible keyboards, locked screens, editable/password nodes and nodes flagged sensitive on API 34+. It prefers a large scrolling subtree and checks visible bounds and available character rectangles. It skips common controls, filters links, uses exact role hints for omissions, favors descendants over duplicate wrappers, and orders by screen coordinates.
- Scan waits for two equal samples (up to four attempts, 220 ms apart), requests down/forward using accessibility actions and waits 550 ms before sampling again. API 35+ granular scrollers get a 65% request. No gestures. Limits are 120 moves, 180 seconds, 80k UTF-16 units, 1200 visited nodes and 60 levels. An already dispatched action may finish after Cancel.
- Probe accepts immutable Frame values (source, text, diagnostics and uncertain start). It only appends a new suffix after unique adjacent word overlap of at least three words. No global deduplication. A gap, stall, cap or changed source stops commitment. Scan returns in-memory Result(summary, text). Future M1 should replace flat text with the typed boundary in SPEC section 5 after validation.
- SpeechProof passes one chunk at a time to an installed English voice marked offline. Uses the lifetime of the enabled accessibility service for this experiment. No foreground playback service, focus management or notification yet. No screenshots, OCR, archive, backend or telemetry.
- “views” counts committed samples. Node, text, marker, character-located block counts and scroll status describe the final sample examined, which can be rejected. “Possible end” means a scroller lacked forward action. No scroller gives viewport-only partial status. Neither proves full coverage.

### Evidence and open risks

- Clean offline Gradle unit test, debug APK assembly and lint succeeded. JUnit 14 passed, 0 failed/skipped. Includes a synthetic 58-view sequence, overlap ambiguity, repeated paragraphs, cancellation, wrong source, limits, clipping and speech chunk boundaries. No lint issues. These tests do not run Android services.
- Verified v2 debug signature, alignment and packaged manifest. No uses-permission entries. Android controls accessibility binding. Delivered MITA-Reader-M0.apk SHA-256 `3a76d5d4c9686bb358e3a5f5f084d249913b6e5b4554a65bc7f6807e332aaada`. Do not commit or distribute the debug key. A build signed by another key needs uninstall/reinstall.
- Spec matched the upload byte-for-byte (SHA-256 `377dae5b201fba229e709d547a94e1c739374c86677c3de53a96e6a328227bd1`).
- Cloud setup script and startup instructions saved as a draft. JDK, SDK, caches and activation file are outside Git. A fresh checkout of remote main may lack these local work commits. Preserve them before switching environments.
- Android does not expose a reliable secure-window flag through the accessibility window API used here. No attempt to recover hidden content. Only use non-sensitive test chats. Package and window checks cannot detect every in-app navigation, masked string, transient change or app-specific protected view. No guarantee of correct cropping without character locations. Large merged nodes can expose earlier lines. Missing scroll semantics may include chrome. Unsupported role hints may expose code or chart labels. Full-page movement and changing responses may defeat overlap. TTS engine availability, app switching, lock and OEM restrictions are unverified.

### Next action — owner test only

Record Android / One UI / ChatGPT / voice versions, stop message and counts, first and last station, gaps/repeats, controls or visual leakage, cancel and app switch behavior, offline and lock results. Do not request private captured text. If only one screen is collected, distinguish missing text, failed positioning, no scroll action and lost overlap before choosing a targeted M0 correction. Repeat the same fixture after each correction. Wait for explicit validation before M1.

## M0.2 — short-scroll retest, version code 2

**Gate remains closed.** The owner tested build 1 on the S23 Ultra. The service ran, the counts appeared and speech continued with the phone locked. The app seemed to scroll about once and speech probably stopped early. Exact stop reason, boundaries, offline state, app-switch behavior and versions are unknown. No claim of full A08 or extraction success. The owner also missed the menu and skip-ahead controls. Keep those in M2/M3 as specified.

Possible causes include a full-page jump losing overlap or repeated old accessibility text. No device evidence yet distinguishes these. M0.2 requests a 45% native action when granular scrolling is supported. Otherwise, on an advertised forward action, use one 35%-height upward swipe over 560 ms. This adds canPerformGestures to the accessibility service. Only attempt it in a checked, visible, unobstructed scroll area on the default display. Wait for callback, re-resolve the window, and never issue another movement on unchanged text. Foreground checks cannot atomically bind a dispatched gesture to a window, so avoid touching the phone or changing apps during a scan. The OS may finish an already dispatched swipe after Cancel.

The scan now tolerates changing diagnostic counts, delays and blank frames (up to nine samples 240 ms apart per step). Retain strict adjacent overlap, partial outcomes and cancellation guards. Report words, committed views, movement method and count separately. The last sample's node counts still aid diagnosis. No captured text is displayed or logged.

- Offline Gradle build and lint passed, no lint issues. 21 JUnit tests passed, including seven simulated scan-loop cases for delayed updates, empty frames, stalls, gaps, wrong window, timeout and cancellation. These cannot validate actual swipe distances, service activation or ChatGPT semantics.
- APK signature and alignment verified. Same package and signer as build 1. No uses-permission entries. MITA-Reader-M0.2.apk SHA-256 `805846cf984bcd6e88a7634f8ec8f5683238cabdf4ee65143999fd4b5c7a5831`.
- Next: update and re-enable the service, repeat the public numbered test in README. Record the first three result lines before Listen and the first/last numbers heard. If it still stops early, distinguish a lost overlap, unchanged text, covered swipe path and absent forward action. No M1 until owner validates.

## M0.3 — long blocks and endpoint check (version code 3)

The owner reported M0.2 still scrolled once and may have read the whole answer. Exact endpoint and stop reason unknown. Do not assume success or truncation from visible motion. The technical panel was confusing. Ask for the final words heard on a public sample instead of requiring technical messages. Keep M0 open.

M0.2 treated two identical settled text samples as a stall, even if the window moved. One possible explanation is a large accessible block spanning several screens. M0.3 requests a fresh accessibility cache before sampling. During a user-initiated scan it uses only the window ID, time and vertical delta of ChatGPT scroll events to allow two bounded retries across identical text. Each retry requires a new positive delta of at least eight pixels in the same window after dispatch. Repeated text is never appended. No new permissions. Missing or reversed deltas, another scrolling control in the same window or a longer unchanged region can still confound the check. Continue to require unique overlap for different text.

The result now shows initial and final word counts. For the README fixture it also checks whether the Station labels appear consecutively. Only bounded numbers and status are shown. This diagnostic never influences speech or extraction and cannot prove all intervening prose is present. A simpler first check is to use a long public story ending in a unique phrase. If the ending is heard, follow with the mid-answer numbered comparison to test continuity and starting position before accepting M0.

Offline Gradle assembly, tests and lint passed. 26 tests, none failed or skipped. Five new tests exercise long unchanged blocks, retry limits, fresh movement evidence and marker diagnostics. Signature and alignment verified with the same signer as M0.2. No phone test of this build yet. MITA-Reader-M0.3.apk SHA-256 `76ed5c34a0dc44148331726f5b69b3f57e214a823c32bb8352c9f8057bdcabc0`.

## M0.4 — offline phrasing trial, version code 4

The owner confirmed on the S23 Ultra that M0.3 scrolled all the way down and read the whole test story without overlap. This validates the core long-story path on that device. Mid-reply anchoring and real visual exclusion remain unverified. The owner found the speech jarring and asked for a more conversational delivery. This build refines the speech proof only. No shift to cloud voices, rewriting, or a full player.

- The overlap matcher keeps the separator immediately after the last shared token from the newer viewport. This removes the artificial paragraph pause at each scroll while preserving genuine breaks. Updated the tests that previously assumed every scroll started a paragraph. No scroll policy changes.
- Phrasing.kt chooses nearby paragraph or sentence breaks, then clauses, words and finally a UTF-16 safe split if unavoidable. SpeechProof keeps at most two utterances queued, stops both on close, and waits for completion of the last before clearing. No audio files or new dependencies.
- Within the configured engine, rank installed offline English voices by declared quality. Prefer the current voice then local English region on ties. Try the next eligible option if the engine declines one. Actual delivery depends on the engine, and quality ratings can be equal. No pitch, rate or system preference changes.
- Next: compare the same story for rhythm, pauses, voice character, locked playback and correct ending. Ask whether unnaturalness is in the timing or in the voice itself. If delivery remains robotic, compare the preferred Samsung/Google offline engines on the device. Do not assume a different default voice exists or that a cloud service is acceptable.

Offline Gradle assembly and lint succeeded. 34 unit tests passed with no failures or skips, including dialogue, abbreviations, long replies, page joins and voice ranking. No phone listening test yet for M0.4. Signed and aligned APK, same signer as M0.3, SHA-256 `c0591ad40cadaf4bee49affb15a3876b95625ad92fcf0dad53c10cecdce75614`.

## Player build 1 — extraction integration

The owner confirmed the M0 proof and prioritized controls and broad app support. Defer voice engine replacement. One switch enables reading across regular launchable apps, including social feeds, messaging, browsers and mail. Default to ChatGPT. Only look up the current package after activation. Do not inventory or store installed apps. Keep each scan tied to a single app/window. Block system surfaces and launchers. Known browsers must expose a large WebView. Do not collect address bars as fallback. Skip masked strings, editable and sensitive subtrees and aggregated parent text around excluded fields. User-opened public content is the test target. Same-window navigation and app-specific semantics still need device tests.

Scan now exposes immutable committed text after each accepted sample for Stop & listen, and a separate end signal for automatic playback. Existing overlap rejection, interruption, bounds and gesture checks remain. M1 work is partial: no general guarantee of complete direct extraction, clipping, structured roles or visual coverage.
Unit tests: 38 passed, including source changes, opt-in, partial snapshot and end detection.

## Player build 1 — playback architecture

Reading keeps the paragraph, UTF-16 cursor, generation and speed. SpeechPlayer uses the existing offline English voice policy and a two-utterance queue. Seek, pause and rate changes invalidate the old queue. Resume restarts at a sentence boundary if possible. The media service is bound locally by ReaderService. Only session controls cross Android intents. The foreground media notification contains generic position and speed, never source text. MediaSession provides play/pause, previous, next and stop. Audio focus loss and disconnection of headphones request pause. Android 13+ media session notifications are exempt from POST_NOTIFICATIONS (https://developer.android.com/develop/ui/views/notifications/notification-permission#exemptions). The only suppression is scoped to updates of this MediaStyle notification. No notification reader, network service or third-party speech engine was added.

## Player build 1 — interface and handoff (version code 5)

Read across apps is a single opt-in switch in the MITA activity. No per-app selection is required. The user named Chrome, Firefox, X, Reddit, Facebook/Marketplace, Messenger, Claude, Messages, Gmail and Outlook/Hotmail. These are device test targets, not claims of compatibility. At launch the app checks the accessibility setting. The service overlays a movable round icon, word count and Cancel/Stop & listen, partial Listen/Retry/Close, automatic playback at the detected end, and a draggable half-opacity player with opaque controls. Collapse keeps immediate play/pause and the speed label. Playback ends on completion, close or service teardown. Settings stored in SharedPreferences are limited to cross-app opt-in and one of four speeds.

- Build: from /workspace/mita-screen-reader source /workspace/scratch/activate and run `./gradlew --offline assembleDebug lintDebug`. For the optional Android 15 simulations run `JAVA_TOOL_OPTIONS=-Duser.home=/workspace/scratch ./gradlew --offline -PuiTests -Pandroid.useAndroidX=true testDebugUnitTest` in this prepared workspace. New machines may need online Gradle and Maven Central access to warm caches. The simulated Android runtime is confined to optional tests. The writable home avoids the Robolectric lock file error in this cloud workspace.
- 44 tests passed with zero skipped. 41 pure JVM tests plus 3 Android framework simulations (home scope switch, overlay UI including Stop & listen and expand/collapse, service transport and speed persistence). These do not test real app content, foreground service policy on Samsung, actual audio output or locks, Bluetooth, rotation, slider touch handling, drag bounds, or third-party gestures. The lock-screen success in M0 was before the new media service.
- Remaining limitations: sensitive or page-specific UI may not be distinguishable. Browser containers and scrolling actions vary. A feed has no reliable end. Use Stop & listen. Paragraphs depend on accessibility block and blank-line boundaries. A single large merged node may have no seekable paragraph breaks. Speech can repeat a sentence on seek or speed change. Unconfirmed endings can be partial. The M1–M3 feature set remains under test. No OCR, screenshots or voice-engine replacement.
- Next: follow the README using harmless content. Verify controls on the S23 Ultra first, then Chrome and another requested app. Record which app and which user action failed, without asking for private data. Preserve the working offline path. No broad app inventory, package list upload, or internet permission.
- Assembly and lint passed. SHA-256 of MITA-Reader-Player-1.apk is `d0d343c09e4a96dfdfe9311e1d08c9c7a1a3c5b4b051e892b9f1cdb73542ebe5`. Verified alignment, v2 signature and same signer as M0.4. Only foreground service and media playback foreground service permissions in the packaged manifest.

## Player 2 — speed changes (version code 6)

Owner observed that fast rate changes restarted the same passage. Confirmed in Player 1: every tap called restart(), stopped the engine, invalidated callbacks and returned to the nearest sentence. Rate changes now leave the generation, speech engine, in-flight parts and cursor intact. SpeechQueue submits the latest speed at the next unsent phrase, normally within a few seconds. Uses a 76-character maximum with sentence/clause breaks, prefetch only within ten characters of the end when range callbacks are supported. Engines without range callbacks advance on completion. A prefetched phrase retains its original rate. Pause/seek still flush and resume from safe boundaries.

Offline unit tests passed including a synthetic 120-word read with 17 rate changes per phrase and no range callbacks, prefetched voice behavior, and pause/seek invalidation. Verify latency and gaps between short phrases on the S23 Ultra. This is not real-time audio stretching.

## Player 2 — Firefox collection

Player 1 scrolled once on the owner's Firefox page, with and without a pop-up, and spoke the collected text. The full endpoint was not confirmed. The exact failure is unknown. No page URL, private text, browser build or live Android accessibility tree was needed or collected.

- Firefox only: shorten movement to preserve overlap, wait for stable web geometry, and keep using guarded swipes if a still-scrollable WebView loses its forward action. A stationary verification swipe with unchanged backward-only controls and no advancement can indicate an end. Other stalls remain partial.
- Track unique, non-link prose blocks moving upward as independent evidence when Firefox supplies no scroll delta. Tolerate a repeated paragraph or a remaining suffix for at most five consecutive confirmed moves, with no duplicate append. Handle repeated short links pinned at page edges only when a unique prose overlap still joins the article. This does not dismiss pop-ups, guess missing words or bypass blocked windows.
- Partial results now show a plain description (for example, “I lost my place between screens.”). If a retest fails, ask for the message, not technical counters. Test the same public article with and without browser Reader View if available. Firefox may expose incomplete, static, changing or nested web content. Confirm actual final words as well as visible scrolling.
- Final build verified with offline Gradle Android 15 simulation suite, assembly and lint. 53 tests passed, zero skipped. Firefox cases are synthetic. Player 2 uses the Player 1 signing certificate with no additional permissions. Verified v2 signature and alignment. MITA-Reader-Player-2.apk SHA-256 `b28abb42716ee27e28662aafb730a9c0c73a80755f7af2bd8ec5e11dcd5a7c72`. Physical verification pending.

## Player 3 — playback speeds (version code 7)

The owner chose 2× by default and exactly 2×, 2.5×, 3× and 4× as the new presets. This supersedes the original speed choices in SPEC.md. Existing 1×, 1.25× and 1.5× preferences fall back to 2×. Higher selections made with Player 3 persist. The voice engine still applies changes at the next unprepared phrase and can limit the effective rate. Offline unit tests passed including the upgrade, labels and repeated rate changes. Verify actual pace on the phone.

## Player 3 — recovering Firefox overlap

Player 2 stopped on the Galaxy S23 Ultra in Firefox after one scroll at about 170 words on [Google Android Help](https://support.google.com/android/answer/12623953). The reported “I lost my place” message identifies a rejected overlap between nonblank screens. It does not establish which part of the layout changed. The environment blocked access to that page. All article fixtures here are synthetic. No browsing identifiers or device text were collected.

- Keep the exact match first. For Firefox alone, if that fails, look for the previous tail inside the new viewport so a changing heading, inline link or partial first line can precede it. Eight consecutive complete words with at least five distinct words and 25 characters must be unique on both screens. The ninth must match or complete the previous screen's clipped final word. Only append the original suffix. Never jump over unmatched intervening prose. A stationary edge label can be excluded if the underlying prose moved. Footer positions are relative to the bottom when the toolbar contracts.
- On a Firefox mismatch, wait 400 ms and collect another settled sample in place once. Do not act on a rejected frame. A changed heading with no new prose requires movement to continue under the existing retry limit. Persistent gaps stay partial. Other sources retain exact matching.
- The 170-word test spans four simulated views with changing headings, an inline link and a clipped word. It expects exactly 290 words in order after three moves. Other cases cover an ambiguous anchor, toolbar height, stationary content, delayed updates and genuine gaps. A passing fixture cannot establish that Firefox exposes enough text on the actual page.
- Next device check is the same page in ordinary Firefox, starting at the top. Confirm it scrolls past one move, reads the final instructions once and starts at 2×. If it fails again, note any short stop message. Compare Firefox Reader View if available. Remaining risks include pages without shared text, ambiguous repeated controls and late browser reflows.
- Verification completed with the offline Android 15 simulation suite, assembly and lint. 60 tests passed with zero skipped, including 12 Firefox tests and 3 Android framework simulations. Lint found no issues. Confirmed APK alignment, v2 signature, same signer as Player 2, and only the two existing foreground service permissions. MITA-Reader-Player-3.apk SHA-256 `8c0cecce458bde4363f27bef60c52bc43ee4c6048898fbf3b65bb376f6a9234f`. No physical Firefox verification yet.

## Player 4 — relative listening speeds (version code 8)

The owner reported the Player 3 Firefox retest worked on the Galaxy S23 Ultra. This resolves the reported one-scroll failure for that check. Other Firefox pages remain unverified. No extraction or scrolling changes in Player 4.

The owner found Player 3's default too fast and requested 1× at the original 1.5× pace and 2× at the original 3× pace. Keep the four V0.1 labels. The UI, notification, media session and preferences all use relative speeds. SpeechQueue applies the 1.5 factor once per new phrase. Existing queued phrases keep their rate. On-device voice timing may differ from the requested rate.

| Button | Android speech rate |
| --- | --- |
| 1× (default) | 1.5 |
| 1.25× | 1.875 |
| 1.5× | 2.25 |
| 2× | 3.0 |

Use a separate relative_speed key so the old absolute speed of 2 cannot be mistaken for the new maximum. Upgrades start at 1× and subsequent selections persist. Cross-app permission preferences are unchanged. Test on the S23 Ultra for a comfortable default, forward progress across taps and a remembered choice on the next reading.

Verified with offline Gradle assembly, lint and 62 passing tests, zero skipped. The tests include all four requested engine rates, rapid changes, the Android 15 player labels and an upgrade from the legacy saved 2× with subsequent relative speed persistence. Lint found no issues. Verified APK alignment, v2 signature, same certificate as Player 3 and unchanged permissions. MITA-Reader-Player-4.apk SHA-256 `45926e1be2c33da1b0b53d94a23bc4583cbbb33b647ebad7c26fb725923c1430`. Actual audio on the phone remains to be checked.

## Player 5 — MITA House and listening pace (version code 9)

On the S23 Ultra the owner found Player 4's 1× too fast, reported periodic pauses and asked for the supplied MITA House logo. The original graphic was a screenshot with a coral M-shaped house and green doorway above a wordmark. The new Android vector reproduces the house on a cream disc at 56 dp when idle and 48 dp on the collapsed player. The wordmark would be hard to read at this size. The launcher and notification icons are unchanged. The screenshot itself is not stored.

The relative presets and saved choice remain unchanged. The speech engine now receives 1.25, 1.5625, 1.875 and 2.5 respectively for 1×, 1.25×, 1.5× and 2×. Android may round rates. Select 1× if a higher speed was previously saved.

The 62-test offline suite including Android 15 overlay simulations, APK assembly and lint passed for the pace and bubble changes.

## Player 5 — sentence flow and offline voice setup

The regular pauses reported in Player 4 are consistent with the 76-character limit introduced in Player 2 to improve speed-change response. The owner also found the voice mechanical and reported missing punctuation cues. This change addresses what MITA sends the engine. Only listening on the phone can assess delivery.

- SpeechQueue aims for a sentence boundary at or beyond 90 characters and can look ahead to 360 characters within the engine limit. Longer runs fall back to earlier sentence, clause, word or UTF-16 safe boundaries. Punctuation, quotes and source words stay intact. Speech-only paragraph preparation reconnects detached punctuation and likely lowercase continuations after a small set of connecting words or marks. This heuristic can combine two fragments into one slider step. No change to screen extraction.
- Prefetch one successor within 24 characters of the end for engines that report position. If the first phrase completes without word progress, queue at the start of subsequent phrases until a progress report arrives. Never queue more than two. A rate tap does not flush audio. The change can take longer, particularly with a prefetched long sentence. No code to alter pitch or invent pauses.
- Open voice settings launches the phone's text-to-speech settings without any document text. If unavailable, the app points to Settings search. The user can compare Google and Samsung engines where installed. The preferred engine is a system setting. MITA does not change it automatically. Start a new reading after switching. Continue to require installed offline English voices, with the existing quality ranking. No additional service, subscription or network permission.
- Verified offline assembly, clean lint, 67 passing tests with zero skipped, including sentence continuity, detached punctuation, no word callbacks, engine limits, rate changes, Android voice shortcut and both MITA House controls. Confirmed packaged drawable, v2 signature, alignment, identical signer to Player 4 and only existing foreground service permissions. MITA-Reader-Player-5.apk SHA-256 `cf38509b0a7a3f70513e9029a3a6d2be70adab75295be1141523ab2629bb6b60`. The V0.1 specification is unchanged.
- Next device check on the S23 Ultra is a long paragraph at 1× with quoted questions and commas, then a rate change and a collapse/expand. If speech still sounds unnatural, compare the same public text on a different offline engine. Distinguish a voice sounding robotic from pauses mid-sentence. Record whether wording repeats or merely pauses. Test the shortcut on One UI. Audio and settings availability remain unverified on hardware.

## Player 6 — punctuation in speech (version code 10)

The owner confirmed the Player 5 speed and MITA House bubble on the Galaxy S23 Ultra. The owner also reported missed and scrambled words and hearing “close parenthesis dot.” No reading or recorded audio was collected. The Player 5 changes affected playback preparation and timing. The scan logic was unchanged. Hearing an overlap problem does not by itself identify where words were lost.

Player 5 could pass a detached closing parenthesis and period to Android as a separate utterance. For speech only, remove grouping brackets, separate adjacent words, attach detached sentence marks, skip punctuation-only blocks and guard the queue against isolated symbols after chunking. Keep words within parentheses, decimals and contractions. No changes to the relative speeds, icon, chosen engine or captured text in this step. Reject entirely nonverbal input before opening a player.

Offline tests, assembly and lint passed for this change, including speech-only punctuation, a symbol run longer than the maximum phrase, and the Android service refusing an all-punctuation reading.

## Player 6 — reading order and overlap

- Candidate processing visits descendants before parents. The old coordinate sort could leave fragments with matching bounds reversed, and horizontal sorting could put the bounding box of a wrapped link before the preceding words. Restore traversal order for browser fragments at the same top coordinate. Native screens keep top-to-bottom, left-to-right order with traversal order breaking ties. Keep repeated browser siblings even when they share a box.
- Previously a match with any one child could drop a whole paragraph. When a fully visible text parent includes every direct eligible leaf in order and adds prose, keep that paragraph once. Never promote the scroll container, a clipped parent, a parent with protected descendants or one with missing children. Continue filtering other wrappers.
- Require three word-bearing tokens before an exact overlap can add text. If exact matching fails, retry with closing punctuation attached to preceding words only for comparison. Preserve offsets into the original next viewport. Keep the existing Firefox-specific recovery and partial result on uncertain joins.
- Tested synthetic three-screen Firefox input from ordered blocks through Scan, Reading and SpeechQueue. Includes a wrapped link, collocated text, isolated closing punctuation, a changing heading and a deliberate repeated word. This exercises the assembly path, not a live third-party accessibility tree or the sound produced by the phone. The cause of the specific S23 Ultra report remains unconfirmed. No change to playback speed, MITA House artwork or voice selection.
- Next check on device is the original passage in the same app. Listen for omitted or reordered words, especially around parentheses and links. If it still fails, the app name and whether the same words are affected each time will help distinguish ordering and voice issues. Do not request private reading material.

Offline assembly and lint passed. All 75 tests passed, zero skipped. Verified signature, alignment, unchanged permissions, packaged house drawable and same signer as Player 5. MITA-Reader-Player-6.apk SHA-256 `41a8b98ddd15c5efd8fd66ecdd0e7911417e6445de477533ba8f94a61484cebb`. The original specification remains byte-for-byte unchanged.

# V0.2 — Contextual & Vision Reader

The owner authorized [the attached handoff](SPEC-V0.2.md), preserved byte for byte. V0.1 remains available in SPEC.md. Continue on capture-v0.2.

## M0 — baseline checkpoint

- Tag reader-v0.1-player6 and work at f8a42185180a034e92e4f14a59b3b080976edbbd. Original signed /workspace/shared/downloads/MITA-Reader-Player-6.apk and matching -source.zip preserved. Hash verified against Player 6 above. Package dev.mita.reader, version 10, min API 33, compile and target 35, JDK 17, AGP 8.9.2, Kotlin 2.1.20. Retain prepared signing environment outside Git. Certificate SHA-256 1929c57b68b76ad4fe5b1cdd341bc3c123302b41a9997d7e4ada52b781a14cc3. Only media and foreground service permissions in baseline. No runtime third-party dependencies.
- Offline Gradle test, assembly and lint succeeded. 75 tests passed, no skips. Use the Player 1 build instructions above. Owner confirmed ChatGPT long answer in M0.3, Firefox in Player 3, pace and bubble in Player 5. Player 6 regression on phone still unconfirmed. No connected handset, USB or KVM. No current ChatGPT, X or Chrome tree dumps or device version evidence. Do not assume labels or view IDs are stable.
- M1 extend Panel and ReaderService for launcher and selection, derive constrained samples from WindowProbe. Reuse Scan, Probe and player. Require container evidence or visibly bounded selection. Do not fall through to the whole page. M2 add short explicit Android local speech sessions, a strict parser and the shared selection path. M3 use source labels and omission markers first, measure model feasibility before any heavyweight runtime. No phone recognition assets, visual model size, latency, accuracy or energy measurements are available here. M4 verify tests, signature, recovery and document device checks.

## M1 — launcher and manual selection

Panel opens Read / Voice / Dismiss. Read offers Read from here or Select section. Opening the launcher performs no scan. Playback uses the original controls. Selection is an explicit accessibility overlay with a 45-second timeout. Tap a highlighted container or drag vertically over the centres of orange fallback blocks. Rotation, cancel, teardown and scope changes discard selection. The scan rechecks foreground source, bounds and content after a tap. No target retry falls through to a page scan.

WindowProbe associates eligible ordered blocks with semantic ancestors. It considers assistant response tags in ChatGPT, tweet containers in X, article roles in browsers and message IDs. These are candidate heuristics from common Android semantics, unverified on the owner's versions. Known controls, reply/navigation regions and article end headings are excluded. A known container with both edges confirmed may complete. Scrolling requires a unique node ID or collection coordinate and an independent overlap check on each move. A clipped start, missing identity, changed item, gap or ordinary visible block yields partial or retry. No automatic backwards scroll. Threads without verified continuity stay unsupported. Voice is reserved for M2.

M1 regression suite passed 80 tests, none skipped. Debug assembly succeeded. Lint reported one touch accessibility warning on the drag selection view. Tap and cancel are ordinary clickable views. Address the warning when wiring the voice path and re-run lint.

## M2 — explicit local voice

The launcher starts a non-exported, secure foreground dialog on Voice only. An explicit RECORD_AUDIO runtime request is separated from accessibility consent. Android's on-device recognition service is required. US English, one hypothesis, no stored transcript, no generic recognizer fallback. Recognition times out in 10 seconds. A 35-second guard covers a missing dialog or permission prompt. Cancel, interruption and teardown invalidate one-shot callbacks. No automatic microphone service. Recognition remains subject to the phone's installed service and offline language pack.

A full-string parser maps known commands into the manual resolver. Unsupported, unavailable and denied cases offer manual reading. Multiple matches require a tap. An uncertain section never becomes a page command. No thread adapter claims continuity. Both voice routes verify the originally active package/window after the dialog closes. No command or capture text is put in an Intent. Speech engine settings for playback are separate from speech recognition.

M2 debug assembly and all 83 tests passed. The selection touch warning is resolved. Moved two voice status strings into resources following lint. Test the US English recognizer in airplane mode with permission granted, denied, cancelled and timed out. No real microphone result or language pack is available in this workspace.

## M3 — visual feasibility preview

- Source-first trial. WindowProbe records a short eligible image/graph/diagram label if available. VisualCatalog inserts session-local references before assembly, strips reserved delimiters from application text, and resolves a temporary Document with ordered, numbered prose, source description, local description and omission blocks. Caption matches and repeated stable IDs are suppressed. Distinct images without reliable identity can still repeat or be missed. Text-only controls still receive a flattened speech string. Code/table markers stay as in Player 6.
- Automatic reading uses accessible descriptions and omissions only. For one explicitly selected unlabeled visual on API 34+, Check requests a screenshot of the selected app window. No full-display substitute. The image must be an eligible visible leaf with matching bounds and no known overlapping protected nodes. Revalidate source and selection, crop, release the full hardware buffer and process only the crop in memory. Cancel invalidates the generation. A late native task can finish only to release resources. One request per selection, 1.8 s capture wait, 6 s work budget, 7.5 s service watchdog and 5 megapixel crop cap. API 33, secure/failed capture, missing evidence and weak results use omission or stop.
- Experimental bundled Google ML Kit Latin text recognition 16.0.1 and image labeling 17.0.9 under [ML Kit terms](https://developers.google.com/ml-kit/terms). No model download on the phone. Dependency metadata and licenses are available in the Google Maven POMs. These are lightweight evaluation candidates, not a final captioning model. Delayed initialization, no INTERNET or network-state permission, no background transport components. No cloud provider or key configured. The DescriptionProvider boundary is replaceable. A remote adapter would require additional user approval, consent UI and a new build. The preview has no upload path.
- Use at most two OCR lines with confidence at least 0.8, or one general label at least 0.9 when appropriate. This cannot establish chart trends, identities, causality or diagram relationships. The reader may use such context from a real source description. No claims about accuracy, latency, battery, peak memory, secure-window results or speech on the S23 Ultra. Numerical elapsed time and process PSS after the latest explicit check are visible in MITA Reader until process exit. PSS is an app-wide snapshot, not peak or model-specific memory. Physical measurements and comparison with source labels are required before choosing a captioning model. I02 remains open.

M3 offline build, lint and 88 tests succeeded including ordered visual references through overlapping screens, caption deduplication, confidence thresholds, omission, expired budgets and interruption. This tests synthetic evidence, not a model on device. The universal trial package was about 95 MiB. The target arm64 build is about 35.4 MiB, including 22,053,680 bytes of native libraries, 1,486,803 bytes of Latin OCR assets and 3,042,638 bytes of image label assets. Lint notes ChromeOS ABI coverage and three AndroidX style suggestions. These do not affect the ARM64 Samsung personal build.

## M4 — Preview 1 delivery and remaining validation

Build from capture-v0.2 with the [README instructions](../README.md#development). Use the prepared JDK and writable Java home. The original APK, preview and recovery files are under /workspace/shared/downloads. Install the preview over Player 6 with the [phone instructions](DEVICE-CHECK.md). The source archive is a git archive of the delivery commit and excludes keys, local paths from local.properties and build outputs.

| File | Version code | SHA-256 |
|---|---|---|
| MITA-Reader-Player-6.apk | 10 | 41a8b98ddd15c5efd8fd66ecdd0e7911417e6445de477533ba8f94a61484cebb |
| MITA-Reader-v0.2-Preview-1.apk | 11 | 82a23d6b46613bd2b7c5878249dd6b7921cf49829546bf95d5d075d098278006 |
| MITA-Restore-Player-6.apk | 12 | b3bfb0922b2cf72521f8ee47ce477428d9fa14c46d40850ab7d382ce5c1c1186 |

- All three APKs pass apksigner v2 verification and zipalign. The package and signer match M0. The clean preview is 37,107,569 bytes, ARM64, SDK 33–35 minimum/target. The merged permissions are RECORD_AUDIO, FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PLAYBACK and a signature-only AndroidX receiver permission. No internet or network-state permission. Accessibility enables window content, gestures and screenshots. No new storage access. Verify actual permissions and background behavior on the phone.
- Recovery was built separately from a git archive of reader-v0.1-player6, changing only app/build.gradle versionCode to 12 and versionName to 0.1-player.6-restore, using the existing signing environment and ./gradlew --offline assembleDebug. Install it via Update only when needed. The original v10 APK cannot normally replace v11. Once on v12, v11 cannot be installed as an update. **Next preview must use versionCode 13 or higher.** No physical installation or rollback has been attempted.
- M4 tightened visual cancellation when source validation fails and prioritized a more specific accessible chart or diagram role over a generic image widget. Added service launcher dismissal, rejected microphone permission with a late callback, ineligible image and adjacent X post tests. The synthetic page [MITA-Visual-Check.html](MITA-Visual-Check.html) embeds its own SVGs, no scripts or requests. Its chart shows 10, 20 and 30 library visits in January, February and March respectively. The visual pipeline must not infer those values from the fixture or from a mere label.
- Clean offline Gradle run with clean testDebugUnitTest assembleDebug lintDebug and -PuiTests passed 92 tests with zero skips, failures or errors. Lint has zero errors and four warnings (ChromeOS x86_64 support, native Switch and two KTX edit suggestions). The 75 baseline tests remain included. No device was connected in adb devices.
- Pending physical checks cover R01–R04 (update, legacy Firefox/ChatGPT continuity, Player 6 punctuation/order retest, transport, locking and interruptions), C01–C05 (long and ambiguous selection in real ChatGPT, X, Chrome, changed windows and stale items), V01–V02 (US English engine and mic lifecycle in airplane mode), I01–I04 and P01–P02 (ordered visuals, privacy, protected captures, cancellation, output quality and resource costs). No claim of full V0.2 acceptance. Start with a single ChatGPT response. Record app/OS versions and outcomes without private content. If only orange blocks are available, investigate actual accessible roles and continuity before widening any selection. Compare a public photo and the known chart on device, including cold/warm elapsed time, memory and energy, before deciding whether a stronger local model is practical. Automatic threads, reverse seeking to hidden starts, full visual reasoning and cloud services are unavailable.

## Preview 1 distribution and source backup

The owner reported that the mobile file preview blocked the 35.4 MiB APK. MITA-Install-Preview-1.zip in /workspace/shared/downloads contains exactly the APK from c46b4a0. The ZIP is 15,950,675 bytes. Extract the ZIP in Samsung My Files and open the enclosed APK for Update. Its extracted SHA-256 matches the M4 table. Actual mobile download remains to be confirmed. There was no app or version change.

The owner approved backing up source history on the separate capture-v0.2 branch at pogprince/mita-screen-reader. Keep main unchanged. The [house icon preview](MITA-House-bubble.png) accompanies the vector in app/src/main/res/drawable/mita_house.xml. This is the cropped bubble design, not the original full wordmark. Keep installers and signing material out of Git. A local project archive alone cannot guarantee future in-place signing. Do not treat the cloud workspace or its links as permanent external storage.
