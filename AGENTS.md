# MITA Reader development

Read [the complete V0.1 specification](docs/SPEC.md) and [handoff](docs/PROGRESS.md) before editing. Preserve SPEC.md byte for byte. Record findings, decisions, build instructions, test evidence and next steps in PROGRESS.md at each milestone. Commit each meaningful milestone locally. Use the existing checkout unless the owner requests a worktree.

**The owner validated the core M0 long-answer test on the Galaxy S23 Ultra and requested cross-app reading and player controls.** The owner also confirmed the Player 3 Firefox retest worked. Preserve both paths. Keep speech offline and defer engine changes. Record each device check separately. Explain device steps in plain language. Ask about material product decisions only. Keep later milestones out of the spike.

- Native Kotlin, minimal pinned dependencies. Keep Android window access, pure extraction/stitching, session control, speech and UI separate. Prioritize correct results over styling.
- User activation only. Restrict reads and scrolls to the original foreground window. Stop on uncertainty. Never bypass restrictions or include passwords, edits, system UI, other apps or the overlay.
- Local and ephemeral only. No network, analytics, AI, clipboard, capture files, captured text in logs, backups or test reports. Use synthetic fixtures. No screenshots in the player build. Only read from explicitly allowed sources after a tap. Use installed offline speech.
- Speeds in the UI, media controls and saved preference are relative to MITA’s 1× pace. Convert to the Android voice rate only once in SpeechQueue. Keep speed taps from restarting speech.
- Test changes with the Gradle wrapper. Check APK signature, permissions and device limitations. Never commit signing material, build artifacts or local SDK paths. Keep installation guidance current.
