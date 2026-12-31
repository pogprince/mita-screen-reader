# MITA Capture V0.2 — Contextual & Vision Reader
## Product specification and coding-agent handoff

**Date:** December 31, 2026  
**Status:** User direction confirmed; ready for implementation against the existing Android project  
**Target:** Personal-use Android application, Samsung Galaxy S23 Ultra first  
**Baseline:** The user's currently working V0.1 MITA Reader APK and its actual source repository. The earlier MITA Reader V0.1 specification is a behavioral reference, not a substitute for inspecting the current code.

## 1. Mission

Evolve the existing overlay reader from collecting visible prose into understanding the specific content the user intends to hear. The Reader remains a module of MITA Capture. The longer-term product is a universal intake layer for MITA Brain, Taste Engine and Vayl, but this release must not implement that broader ecosystem.

**V0.1 reads from the current screen position. V0.2 understands what the user points at, reads only that target, and briefly describes relevant visuals along the way.**

Do not rebuild the application. Preserve the working extraction, assembly, scrolling, playback, overlay, notification and background behavior wherever possible. Extend through small, testable boundaries. The owner has already changed the branding; preserve the existing icon, name and assets. There is no branding task in this release.

## 2. Confirmed scope

| Capability | V0.2 direction |
|---|---|
| Existing scrolling reader | Retain "read from here" and all working playback behavior |
| Activation | Tapping the floating bubble opens a compact launcher; it no longer immediately scans |
| Voice commands | User-initiated speech input, with contextual reading commands |
| Manual reading | Select legacy scrolling mode or target a discrete visible section |
| Contextual boundaries | Identify the intended article, post, response or message and stop at its end |
| Visuals | Local-first, brief and adaptive spoken descriptions of meaningful images, diagrams and charts |
| Model strategy | Prefer on-device processing. Optional explicitly configured cloud provider as fallback; never required |
| Storage | No permanent capture history or Save button; defer to V0.3 |
| Branding | Already completed; leave unchanged |

Not in scope: always-listening wake phrase, generic conversational assistant, dictation expansion, background monitoring, automatic content archiving, persistent personality profiles, Taste Engine or Vayl integration, remote database, synchronization, accounts, new branding or full app compatibility.

## 3. Interaction design

### 3.1 Floating launcher and modes

Current idle bubble opens an immediate scan. Change only that entry behavior. A tap now opens a small overlay with two primary actions:

- **Read** — manual mode.
- **Voice** — press to start a short, user-initiated command.

Proposed manual-mode affordance: present "Read from here" (the existing scrolling reader) and "Select section" (targeted reading), within the Read path. The top level remains the two choices requested by the owner. Keep the path to legacy reading fast. Exact icons, whether the manual options are inline or a compact subpanel, and label placement are delegated reversible UI choices. Reuse the existing visual system and drag/collapse behavior. Do not introduce gesture-only controls that are hard to discover.

```text
Idle bubble --tap--> Launcher (Read | Voice)
                        |           |
                        |           +--> Listen for command --> Resolve intent
                        |                                      |
                        +--> Read from here                   |
                        |                                      |
                        +--> Select section --> Target resolver <+
                                      |                     |
                                      +--- target confirmed -+
                                                 |
                                          Collect / assemble
                                                 |
                                         Playback controls
                                                 |
                                           End / close
```

Opening the launcher alone must not ingest content, scroll, take screenshots, or turn on the microphone. Cancel/dismiss returns to idle without side effects. While playback is active, the bubble retains the existing playback functions; do not replace or terminate a session just because the launcher was tapped. Require an explicit action to replace a running session.

### 3.2 Voice command intent

Implement a small deterministic intent vocabulary first. Speech recognition produces a transcript; interpret supported phrasings with simple rules rather than requiring an LLM for every command.

| Example utterance | Intent | Target and stopping behavior |
|---|---|---|
| "Read from here" / "Read this page" | READ_FROM_HERE | Existing viewport-to-end scrolling behavior |
| "Read this article" | READ_TARGET: ARTICLE | Article body, including relevant headings and visuals; stop before related stories/comments/footer |
| "Read this tweet" / "Read this post" | READ_TARGET: POST | Intended visible post, including its associated content; exclude neighboring posts and replies unless specifically requested |
| "Read this response" / "Read this ChatGPT response" | READ_TARGET: RESPONSE | Intended individual AI response; exclude prior and future messages, composer and controls |
| "Read this message" | READ_TARGET: MESSAGE | Intended discrete message, one sender's content |
| "Read this thread" | READ_TARGET: THREAD | Connected posts only if continuity can be established; exclude unrelated recommendations and replies |
| "Describe this image" / "Read this graph" | DESCRIBE_TARGET: VISUAL | One selected visual; speak a short interpretation and stop |
| "Cancel" | CANCEL | End pending command/selection/ingestion without starting new work |

Support natural variations, but do not broaden an ambiguous command into a whole-screen scan. A voice transcript is not a system command or arbitrary agent instruction. Unsupported intent should prompt the user to try a supported command or use manual reading.

Prefer offline speech recognition where a usable engine or model is available. Verify on the physical device, including installed language assets. No automatic network speech fallback. If local speech recognition is unavailable, show an actionable setup or manual-reading fallback. Remote speech recognition, if considered later, must be opt-in and disclosed. Permission denial must leave manual reading intact.

Acquire the microphone only during explicit command capture, show an obvious listening state, allow cancel, and release it promptly on result, timeout or failure. Do not implement always-on listening.

### 3.3 Manual intelligent selection

In selection mode, identify visible candidate content regions using accessibility semantics and bounds where available. Show a lightweight outline/highlight on eligible content; the user taps the intended article, response, post, message, image or section. Provide a clear exit. Avoid intercepting regular touches outside an active selection mode.

Use the chosen logical content container rather than reading every visible node individually. When it extends offscreen, collect within that same container or identify its boundary via bounded scrolling. If no reliable semantic boundary is available, allow a bounded manual-region fallback or offer the legacy read-from-here mode explicitly. Do not silently treat all remaining screen content as the selected section.

### 3.4 Ambiguity and end conditions

Resolve "this" in the active foreground app, excluding the MITA overlay, system UI, navigation, keyboard and text composer. Prefer a clearly focused, dominant or uniquely eligible visible target. If several plausible targets exist, highlight candidates and ask the user to tap one; do not automatically choose the first item.

Use app semantics, structural evidence and scroll progression to determine target boundaries. A nearby post, next speaker, comments section or recommendation is not part of the selected object merely because it appears below. Long content may need scrolling if offscreen nodes are not exposed. Do not promise no-scroll extraction in every app.

If continuity or a reliable end cannot be established, stop safely and identify the result as partial; offer listen to the collected portion or retry. Do not fabricate a complete result. Explicitly selected target mode is stricter than the legacy read-from-here mode.

## 4. Visual understanding

### 4.1 Desired output

The owner is listening while doing other things. Visual descriptions should provide the missing context, not turn every image into a lengthy essay. Default to one short sentence, optionally a second if essential to convey what the visual demonstrates.

| Visual | Example spoken behavior (illustrative, not hardcoded) |
|---|---|
| Photograph | "The image shows a person standing outside a brick building." |
| Chart | "A line graph compares annual revenue, showing an overall increase over the years." |
| Diagram | "A diagram shows captured content moving through extraction, storage and recommendation." |
| UI illustration | "A mockup shows a floating reader with playback and speed controls." |
| Unclear visual | "A graph appears here, but its labels are too small to identify reliably." |
| Unavailable capture | Retain the existing appropriate omission marker (e.g., "Image omitted.") |

Descriptions are adaptive to purpose: brief for decorative imagery; identify subject, variables/time span and apparent trend for legible charts; identify major components and relationships for diagrams. Read precise values only if legible and supported. Do not guess labels, dates, chart results, identities or causal interpretations. Don't duplicate prose captions unnecessarily. Preserve existing handling of links, code blocks and tables; describe a table only when treated as a visual and confidently interpreted, otherwise omit it as before. Full table/code reading is not required.

### 4.2 Local-first processing pipeline

1. Detect and classify meaningful visual blocks during the existing ingestion pass. Prefer reliable accessibility semantics, alt text and nearby captions; distinguish source-provided text from generated interpretation.
2. Where permitted, acquire a user-initiated screenshot or bounded visual crop. Exclude overlay/system UI, minimize unrelated content, respect secure windows. Don't bypass capture restrictions.
3. Use local OCR for legible labels/text and an on-device visual captioning/understanding model if supported and viable. A feasibility spike must establish actual model compatibility, quality, memory use, latency, battery impact, model/license requirements and installation footprint. OCR alone is not general image understanding.
4. Combine reliable available evidence into a concise description. Use original labels and source captions when possible. If the visual cannot be understood locally, use a conservative omission marker by default.
5. Optional remote model: expose a replaceable interface and a disabled-by-default configuration. Only send the minimum necessary visual crop or text upon explicit informed enablement/authorization; disclose provider/processing and do not transmit full-screen context or private content by default. No required cloud account, paid service, API key or network. Do not ship hardcoded secrets or claim cloud support unless a real configured adapter works.
6. Insert the description into the same relative position as the visual in the ordered document; distinguish generated descriptions from verbatim prose. Prevent duplicate descriptions from overlapping viewports. Preserve playback in airplane mode, even if visual understanding is limited.

Use a bounded time/cost budget per visual and session, and cancellable analysis. Ensure a slow model cannot indefinitely block collection, Stop & listen or playback. Late callbacks must not mutate a closed or replaced session. Prefer completing the ordered buffer before playback, matching V0.1; if visual analysis is incomplete at finalization, use omission markers rather than replaying or disrupting already-spoken content. Dispose of screenshots, crops and model intermediates when no longer needed.

Do not choose a heavy model or cloud architecture before the on-device feasibility spike. Select a small model/runtime using measured results on the user's actual device. If no reasonable on-device model can provide the requested overview, report the measured limitation and viable options to the owner before accepting a fallback-only implementation as full visual understanding.

## 5. Architecture: extend, do not rewrite

Start by inspecting actual source, Gradle configuration, SDK targets, app IDs, current permissions, tests and APK delivery process. The V0.1 design proposed components like ContentExtractor, ScrollController, IngestionCoordinator, BlockAssembler, NormalizedDocument, PlaybackController and OverlayController. Actual code may differ. Adapt to existing interfaces and avoid speculative refactors or duplicating a working service.

Proposed contracts, names illustrative:

- **LauncherController:** two primary mode actions, state transitions, cancel/back, reuse player state.
- **SpeechCommandAdapter:** explicit microphone session, transcript/status, cancel, local-first engine selection.
- **IntentParser:** typed action and target kind from transcript; unsupported/ambiguous result.
- **ContentTargetResolver:** candidates with source window identity, kind, bounds, semantic anchors, confidence/evidence; resolves manual point or voice target.
- **BoundaryStrategy / AppAdapter:** target-specific start/end rules, forward progress and continuity evidence. Use shared generic resolver and targeted adapters only when needed.
- **ContentExtractor / IngestionCoordinator:** reuse existing scroll and assembly logic; optional target constraint, visual block detection and permitted temporary crop access.
- **VisualDescriptionProvider:** local implementation(s), optional remote adapter, bounded request/cancel, confidence/status, source-vs-generated description; no persistence responsibilities.
- **NormalizedDocument / ContentBlock:** ordered original text, omission markers and visual-description blocks with stable session-local IDs, source package/window, completeness and type; preserve existing plain-text playback path. Any future persistent capture module consumes this boundary, but do not create a database or server now.
- **PlaybackController:** unchanged transport semantics; speak assembled blocks in order. No source interaction during playback.

Keep raw extracted prose distinct from derived visual descriptions in the transient document. Preserve source context where already exposed, but do not add a permanent provenance store. Model providers must be replaceable, and a disabled or failing optional provider must not affect text reading. Use module interfaces/classes within the existing application; no separate installable apps or microservices required. Add feature switches for new capabilities during development where useful.

## 6. Incremental implementation order

**M0 — Freeze and inspect (mandatory first gate).** Identify the exact working V0.1 source and artifact. Preserve the current code revision, working APK, signing/upgrade compatibility and configuration; create a release checkpoint/tag or equivalent backup and a separate V0.2 development branch. Never expose keys. Document test baseline. If source or signing/installation requirements are missing, stop and request the actual project rather than start a new app. Verify what is already working on physical S23 Ultra; do not assume the old spec is fully implemented.

**M1 — Launcher and manual targeting.** Implement the two-choice entry. Keep legacy read path intact. Build target resolution and manual selection. Prove ChatGPT single-response boundaries first; then X single-post and Chrome article. Test long and ambiguous cases. Thread and other message apps are secondary; record limitations. If semantic boundaries fail in real apps, validate a manual selection/partial fallback instead of treating broader scrolling as success.

**M2 — Voice commands.** Implement explicit speech recognition, deterministic intent parser and routing to the same target resolver. Test local availability, timeout, cancel, ambiguity and denied permission. No new extraction path just for voice.

**M3 — Visual feasibility and interpretation.** Prove permitted visual capture, ordered placement and deduplication. Compare feasible local recognition options on the target device and record results. Add the brief adaptive local pipeline and optional provider boundary. Use omission fallback and cancellation tests. Do not force cloud integration.

**M4 — Regression and delivery.** Test all old playback functions plus new modes, privacy and failure cases. Produce installable upgrade-compatible APK if the signing path permits, preserve rollback APK, commit source/tests and update documentation with device results and known limitations. If a physical device or signing setup is unavailable, clearly mark unverified tests and provide reproducible procedures; do not claim device validation.

Run regression tests after each milestone and stop to repair breakages before continuing. Deliver small working checkpoints, not a speculative full rewrite.

## 7. Acceptance checklist

| ID | Pass condition |
|---|---|
| R01 | Baseline revision and rollback APK preserved; current branding and app identity unchanged. |
| R02 | Tap idle bubble opens Read/Voice without performing capture or enabling microphone. Dismiss works. |
| R03 | Read from here retains the current successful scan/assembly behavior; Cancel and Stop & listen still work. |
| R04 | Existing play/pause, speed presets, seek/paragraph navigation, background playback, lock-screen controls, drag/collapse and expanded-player opacity remain intact where present in baseline. |
| C01 | In ChatGPT, select or voice-request one response; read just that response from its true accessible start to its end, including offscreen content when obtainable; no previous/next response. |
| C02 | In X, target one post and stop before unrelated replies/posts; report partial or unsupported if boundary cannot reliably be established. |
| C03 | In Chrome, target a long article and stop at body end; avoid site chrome, ads and related links where identifiable. |
| C04 | With multiple plausible targets, user can choose; no silent whole-page fallback. Manual selection and voice use shared target resolver. |
| C05 | App switch, changed target, stale node, scroll stall, timeout and permission revocation terminate safely; partial collection is labeled. |
| V01 | Explicit Voice action recognizes supported commands and routes correctly; mic is disabled promptly after result/cancel/timeout. |
| V02 | Offline speech failure or permission denial leaves manual reader fully operational; no silent remote recognition. |
| I01 | Mixed prose/images/chart/diagram reads verbatim prose in order and inserts brief appropriate descriptions/omission markers in correct positions, without duplicated visuals. |
| I02 | Test local description of a simple photo and a legible chart with known axes/trend; report factual accuracy, latency and model/device footprint. No invented values. |
| I03 | Unclear image, missing model, blocked screenshot, cancellation or optional remote error returns safe omission behavior; reader remains usable offline. |
| I04 | No protected-window bypass, no unrelated full-screen upload, no remote processing without explicit configuration/authorization. |
| P01 | No permanent archive, screenshot retention, voice recordings, captured-content logs or new required backend; session teardown discards content. |
| P02 | Original text/derived description separation and completeness metadata survive assembly; no fake output from unavailable providers. |

Use automated fixtures for intent parsing, target and boundary rules, state transitions, deduplication, provider timeouts, cancellation, and ordering. Physical integration tests are essential: record Android version, app versions and actual outcomes. Minimum release-validation apps: ChatGPT, X, Chrome. Do not claim universal compatibility.

## 8. Future pass — expressly deferred

V0.3: Universal Capture & Inbox, including explicit Save/Remember action at or after playback, image and screenshot retention, video URLs and links, document/file ingestion, a private on-device searchable store and eventual export/sync options. Keep original content and source distinct from derived metadata; later MITA Brain can derive user-editable interest signals with permission. Saving does not imply agreement or endorsement. Do not implement these now. The transient document/visual block contract should make future integration possible without changing playback.

## 9. Assignment to the coding agent

Work against the existing MITA Reader repository, not a blank project. First report:
1. Source revision and rollback artifact location; working baseline and tests.
2. Actual module boundaries and proposed minimal changes.
3. Target-app accessibility findings and your plan for target start/end resolution.
4. On-device speech and visual feasibility (including limitations, local model size/latency and optional fallback plan).
5. Milestone breakdown and any true blockers.

Then implement the milestones in order. Make reversible technical choices and document them. Do not overhaul UI, change branding, require a paid service, enable ambient voice listening, build persistence or sync, or introduce unrelated MITA features. Validate each new module before moving on.

The final handoff back to the owner must include source changes, install/build instructions, upgrade and rollback instructions, actual test results, known limitations, and a concise summary of what works locally. If an unverified or unsupported feature cannot be completed, be explicit and retain the original working behavior.

**Decision status:** User-confirmed: prioritize local visual understanding with optional hybrid capability; brief adaptive descriptions; two-choice launcher instead of automatic scanning on tap; persistent storage deferred to V0.3; branding already done. Previously agreed: manual intelligent selection, contextual voice commands and target boundaries, modular expansion with preservation of V0.1. Proposed engineering defaults: exact manual sub-menu affordance, local engine/model selection, ambiguity thresholds, provider contracts, detailed milestone/test ordering. Resolve those from repository inspection and physical-device measurements.
