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
