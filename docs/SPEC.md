# MITA Reader
## V0.1 — Product & Engineering Specification

**Status:** Ready for feasibility spike and implementation  
**Date:** December 29, 2026  
**Product:** MITA Capture / Reader module  
**Target:** Android, Samsung Galaxy S23 Ultra first  
**Distribution:** Personal-use, sideloadable APK

---

## 1. Product objective

Turn on-screen written content into continuous spoken audio without selecting, copying, pasting, or switching to a separate reader app.

The user frequently reads long AI responses while performing other tasks. Written AI interaction remains the preferred workflow; MITA Reader adds asynchronous listening to the existing experience, rather than replacing it with a conversational voice assistant.

**Core principle: Extract → Assemble → Listen.** Separate content ingestion from playback. The original app is needed only during ingestion. The reader is a standalone utility and the first reusable component of MITA Capture.

### Definition of success
From a scrolled position in the ChatGPT Android app, activate the floating reader, collect the remaining content, and listen while switching apps or locking the phone. No copy/paste, cloud account, or mandatory LLM processing.

## 2. Scope and decisions

| Feature | V0.1 |
|---|---|
| Start position | Uppermost visible eligible text at current scroll position; no automatic scroll to top |
| Collection | Direct extraction when complete; otherwise controlled downward scrolling and chunk assembly |
| Stop controls | Cancel; Stop & listen |
| Playback | Begins after collection completes or user stops collection |
| Floating player | Persistent across supported apps; draggable and collapsible |
| Expanded player | Background at 50% opacity; controls and labels fully opaque |
| Speed | 1×, 1.25×, 1.5×, 2×; remember preference |
| Navigation | Pause/resume, previous/next paragraph, seek through collected content |
| Background playback | Across apps and while phone is locked; system media controls |
| Visual content | Identify, announce, and skip where detectable |
| Extraction fallback | Local OCR for otherwise inaccessible prose where supported |
| Storage | Temporary session only; persist settings, not captured content |
| Runtime AI | None required; native Android TTS with installed offline voice |

**Not V0.1:** Voice activation, article-aware commands, graph/image interpretation with AI, permanent capture history, search, synchronization, accounts, browser extensions, iOS, cloud TTS, or integrations beyond reusable extraction code. Do not implement the broader MITA Capture product in this build.

## 3. User experience

### 3.1 State flow

```text
Idle (floating bubble)
         │ Tap
         ▼
Ingesting ── Cancel ──────────► Idle (discard)
         │
         ├── Stop & listen ──► Finalize collected text
         ├── End reached ────► Finalize collected text
         └── Interrupted ────► Partial / retry choice
                                     │
                                     ▼
                          Playing ◄──► Paused
                                     │
                              End / dismiss
                                     ▼
                              Idle or replay
```

### 3.2 Idle and activation

- Small, movable, fully opaque floating bubble over supported foreground apps.
- Tap to start reading from the uppermost visible eligible content, proceeding in normal reading order (top-to-bottom, left-to-right for English).
- Do not jump to earlier content. If the first paragraph is partially clipped, start with the first reliably recoverable visible text or sentence; avoid reading earlier off-screen material when possible.
- Do not capture system controls, the MITA overlay, the text composer, keyboard, or other unrelated windows.

### 3.3 Ingestion

- Show a compact overlay with “Collecting content…”, an optional word count (not a fake percentage), **Cancel**, and **Stop & listen**.
- First attempt direct extraction of all reliably accessible content from the starting position onward.
- If content is virtualized or incomplete, scroll the original app down in bounded, overlapping steps, collecting newly exposed text. Wait for the viewport to settle before sampling.
- Keep the source app in the foreground. Do not try to continue scrolling it while the user is in a different app.
- Cancel: halt pending extraction and scroll actions, discard session, return to idle without playing.
- Stop & listen: halt new scrolls immediately, retain only committed content through the last collected viewport, assemble it, and start playback. The stop boundary is the collected chunk, not an exact pixel or word boundary.
- Natural end: automatically finalize and begin playback. If the content ends without a reliable end signal, indicate that collection may be incomplete rather than claiming success.
- If the user leaves the app mid-ingestion, the screen changes unexpectedly, a permission is revoked, or collection stalls, stop and offer the collected portion or retry. Never collect a new app into the existing session automatically.

### 3.4 Playback overlay

```text
 Expanded (illustrative)              Collapsed
 ┌──────────────────────────────┐
 │ MITA Reader         ─     ×  │      [ ◖))  ||  1.5× ]
 │ ━━━━━━━●━━━━━━━━━━━━━━━━━━━━ │
 │ Paragraph 8 of 22            │
 │       |◀      ||      ▶|     │
 │     1×  1.25×  [1.5×]  2×     │
 └──────────────────────────────┘
```

- Expanded surface: **50% background opacity** (alpha 0.50); controls, icons and text remain 100% opaque. Underlying app remains visible. Use contrast-aware foreground styling without increasing the panel opacity.
- Collapsed bubble: opaque, draggable, remains readily accessible; tap to expand, with quick pause/resume and current speed.
- Expanded controls: previous paragraph, play/pause, next paragraph, progress scrubber, speed selector, collapse, and close/end session. Progress may use paragraph or text position rather than misleading audio duration.
- Tapping outside the overlay must interact with the underlying app normally. Drag within screen bounds and account for rotation/insets. Preserve bubble position when practical.
- Play only the assembled buffer. No continued screen collection while listening.
- Pause/resume retains position (resume at the nearest safe sentence boundary if exact TTS position is unavailable). Changing speed must not restart the session.
- Previous/next navigates logical prose blocks. Seeking uses the same block index; long paragraphs can contain multiple smaller utterances.
- Start a new reading session only after the existing one ends or the user explicitly replaces it.
- Keep the player accessible across supported apps. When the phone is locked or the system suppresses overlays, provide compatible notification/lock-screen media controls instead.
- Closing the player ends playback and clears the temporary buffer.

## 4. Content policy

| Content type | Playback behavior |
|---|---|
| Prose | Read as written; do not summarize or paraphrase |
| Headings | Read, with a natural pause |
| Bullets / numbered lists | Read in sequence |
| Graph / chart | “Graph omitted.” Do not read axis labels indiscriminately |
| Image / diagram | “Image omitted.” or “Diagram omitted.” |
| Tables | “Table omitted.” |
| Code blocks | “Code block omitted.” |
| Raw URLs | Skip the URL; retain meaningful surrounding prose/link labels |
| Navigation, icons, repeated app chrome | Ignore |
| Unknown detected non-prose block | “Visual content omitted.” |

Preserve omission markers in the position of the original block. No fabricated visual explanation. Identification is best-effort: accessibility semantics may not expose every visual. OCR must not blindly vocalize a chart's labels; prefer accessible prose boundaries and suppress unclassified dense visual regions where possible. If classification cannot be done reliably in the first target app, document the gap and test a targeted rule rather than claiming universal support.

## 5. Architecture and engineering direction

Native Kotlin Android app. Keep extraction, ingestion orchestration, playback and UI separate. No backend.

```text
Android source window
  ├─ Accessibility node extractor (primary)
  └─ Screenshot + local OCR adapter (fallback)
                 │
                 ▼
  Ingestion coordinator / scroll controller
                 │
  Classification → ordering → overlap stitching
                 │
                 ▼
       Normalized document (session buffer)
                 │
                 ▼
  TTS playback controller / media service
                 │
      Floating overlay + notification controls
```

### Module contracts (proposed)

- **SourceWindowResolver:** select the initiating package/window and content bounds; exclude own overlay and system windows.
- **ContentExtractor:** return ordered blocks with text or omission type, optional bounds, source identity and extraction confidence. No persistence or speech code.
- **ScrollController:** select content scroll container, request downward movement, await stabilization, observe actual progress, and cancel.
- **IngestionCoordinator:** manage session identity, cancellation, limits, source changes, completion reasons and direct-vs-scroll selection.
- **BlockAssembler:** remove parent/child duplication, distinguish chrome from prose, match adjacent viewport overlap without deleting meaningful repeated phrases, preserve order and markers.
- **NormalizedDocument:** ordered blocks with stable session-local IDs and type (paragraph, heading, list item, visual marker), source package and completeness status. This is the future Capture handoff boundary.
- **PlaybackController:** immutable document + current block/utterance cursor, state and rate; serialize transport commands and ignore stale callbacks after stop/seek.
- **OverlayController:** state-driven UI only; no capture business logic. Settings store persists speed and optionally bubble location.

### Android implementation guidance
- AccessibilityService with explicit onboarding and user-enabled access. Use applicable accessibility tree/window APIs and supported scroll actions before considering controlled gestures.
- Use an accessibility overlay rather than introducing a separate overlay permission unnecessarily.
- OCR fallback: user-initiated screenshot capture where permitted, local OCR engine, crop to eligible content when possible, discard images promptly. Do not attempt to bypass protected or secure windows. If screenshot access is unavailable, report it. Validate with offline language assets.
- Native TextToSpeech: initialize installed voice, split text at safe sentence boundaries and track utterance completion. Evaluate native TTS streaming versus temporary local synthesis/playback only if needed for robust transport. No network-dependent voice required.
- Use a compatible media playback foreground service and media session for audio focus, notifications, lock-screen transport and background playback. Handle calls, other media, Bluetooth changes, OS interruptions and process death honestly. Store no permanent audio; delete temporary artifacts when done.
- Keep permissions minimal: accessibility consent, foreground service/media playback requirements, and notification permission where applicable; add screenshot capability only if the implemented fallback uses it. No broad storage, microphone, accounts or internet permission required for an offline build with bundled OCR/installed offline TTS.
- Pin SDK/dependency versions after inspecting the target device and validating current Android requirements. Validate sideloaded accessibility enablement on the physical S23 Ultra; OS/OEM restrictions may require manual onboarding.

### Collection guardrails (proposed implementation defaults)

Use overlapping viewports and ordered suffix/prefix matches instead of global text deduplication. Retain legitimate repeated paragraphs. Re-resolve stale accessibility nodes after a scroll. Require evidence of advancement and new content before appending. Use bounded retries and an adjustable safety cap (initial proposal: 120 scrolls or 3 minutes per session). On cap, interruption or inability to establish continuity, stop and label partial collection, with listen/retry options. Do not substitute guessed text. Tune caps on device; prioritize accuracy over raw speed.

## 6. Privacy, safety and reliability

- Ingest only after user activation and only from the selected foreground content.
- Never silently collect other apps, passwords, masked fields, private notifications, or protected windows.
- Do not transmit content, screenshots, voice, or logs to a backend. No analytics SDK.
- No persistent capture archive. Clear session content and temporary audio on explicit close/cancel and normal teardown; prevent sensitive content from entering debug logs or crash reports.
- Clearly explain accessibility access and how to disable the service. If access is revoked, stop collection and hide overlay.
- Use a supported offline voice; if unavailable, provide actionable setup instructions rather than silently switching to a cloud voice.
- No guarantee of all-app support: apps differ in accessibility semantics, scroll behavior, secure window policies and rendering.

## 7. Development sequence and rough token budget

| Milestone | Deliverable | Estimated coding-agent tokens per milestone |
|---|---|---:|
| M0 — Feasibility gate | Physical ChatGPT test, accessibility tree inspection, scrolling and stitching proof, background TTS proof | 20–40k |
| M1 — Extraction | Normalized blocks, start anchor, direct/scroll collection, cancellation and omission markers | 45–85k |
| M2 — Playback | Native TTS, cursor, paragraph controls, speeds, background and system controls | 30–55k |
| M3 — Overlay | Idle/ingestion/player states, drag/collapse, opacity and onboarding | 20–40k |
| M4 — Fallback & QA | Local OCR fallback, failure handling, device testing, APK and setup notes | 35–80k |
| **Total** | **Reliable personal-use V0.1** | **150–300k** |

Planning estimate, not metered usage or a subscription quota. No mandatory runtime AI tokens. Prototype aspiration: 50–100k; plan a weekend for personal-use V0.1, contingent on target-app compatibility. OCR or app-specific extraction and lock-screen playback difficulties could push cost/time higher.

**M0 is the first gate.** Before polishing UI, confirm that the actual ChatGPT Android app permits reliable reading from the selected viewport through a long response. Test whether semantic information is adequate to exclude a chart/code/table. If it is not, evaluate permitted local OCR and limited app-specific adapters. If no approach achieves the primary use case, report findings and revise the plan before committing the remainder of the budget.

## 8. Acceptance tests / definition of done

Physical target device validation is required. Automated tests should cover normalization, boundary detection, state transitions and cancellation; device tests cover integration.

| ID | Pass condition |
|---|---|
| A01 | Sideload APK, enable reader with clear consent, and activate bubble without clipboard interaction. |
| A02 | Starting midway through a long ChatGPT reply reads from the first eligible visible text onward, not from the beginning of the conversation. |
| A03 | An accessible full document is collected without unnecessary scrolling; a virtualized long document is assembled from overlapping viewports with no missing/duplicated test passages. |
| A04 | Stop & listen ends new scroll action and plays collected content only; Cancel ends collection and plays nothing. |
| A05 | End-of-content completes automatically. A stuck scroll, app change or limit produces an explicitly partial result rather than a loop or silent truncation. |
| A06 | Fixture containing headings, bullets, image, chart, table, code and URL reads prose in order; recognized non-prose types produce a single corresponding marker and do not read raw chart labels or code. Validate real-app behavior and record unidentified visuals. |
| A07 | Pause/resume, previous/next paragraph and seek retain a coherent reading cursor; all four speed presets work; saved speed survives app restart. |
| A08 | Playback continues while switching apps and during normal screen lock; supported media notification controls operate; interruptions and audio focus are handled. |
| A09 | Expanded player's background has alpha 0.50 while controls are opaque. Drag/collapse works; touches outside overlay reach the underlying app. |
| A10 | OCR fallback recovers readable prose from a permitted screenshot when accessibility text is absent, otherwise reports the limitation. No screenshot retention. Protected content is not captured. |
| A11 | With installed offline voice/OCR assets, capture and playback work in airplane mode. No content is sent over the network. |
| A12 | Closing/canceling removes transient content; logs contain no captured text; permission revocation stops capture. |
| A13 | Smoke-test a long article in Chrome and another supported text app (e.g. Claude). Record app/OS versions and compatibility limitations; ChatGPT remains the primary release gate. |

### Delivery checklist

- Installable APK and source repository (Gradle build, pinned dependencies).
- README: install, enable/disable permissions, offline voice setup, usage, target OS/device, known limitations.
- Automated tests and physical-device test results; no untested compatibility promises.
- No mandatory external server or AI key.
- Extraction interfaces documented for future MITA Capture integration.

## 9. Future direction

The Reader is the first consumer of a common ingestion pipeline. Later consumers may use the same normalized document for saving, indexing, tagging or AI-assisted interpretation. Future voice commands such as “read this article” may add document-aware boundaries rather than simply starting at the current viewport. Optional visual understanding can explain graphs and tables instead of skipping them. These are separate milestones, not scaffolding to overbuild now.

## 10. Implementation references

Official Android developer documentation for the engineering spike:
- AccessibilityService: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
- Accessibility scroll actions: https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo.AccessibilityAction
- Accessibility windows: https://developer.android.com/reference/android/view/accessibility/AccessibilityWindowInfo
- TTS utterance callbacks: https://developer.android.com/reference/android/speech/tts/UtteranceProgressListener
- Media session service: https://developer.android.com/reference/androidx/media3/session/MediaSessionService

**Decision status:** User-facing behavior above reflects the agreed V0.1 discussion. Technical implementation details, safety caps, partial-session UX, and test fixture choices are proposed engineering defaults; adjust during the feasibility spike without expanding product scope.
