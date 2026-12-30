# MITA Reader handoff

## Plan and current gate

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
