# MITA Reader development

Read [the current V0.2 handoff](docs/SPEC-V0.2.md), [original V0.1 reference](docs/SPEC.md) and [progress](docs/PROGRESS.md) before editing. Preserve both specifications byte for byte. Record findings, decisions, build instructions, test evidence and next steps in PROGRESS.md at each milestone. Commit each meaningful milestone locally. Use the existing checkout unless the owner requests a worktree.

**The owner validated the core M0 long-answer test on the Galaxy S23 Ultra and requested cross-app reading and player controls.** The owner also confirmed the Player 3 Firefox retest worked. Preserve both paths. Keep speech offline and defer engine changes. Record each device check separately. Explain device steps in plain language. Ask about material product decisions only. Keep storage, sync and always-on monitoring outside V0.2. Do not change branding.

- Native Kotlin, minimal pinned dependencies. Keep Android window access, pure extraction/stitching, session control, speech and UI separate. Prioritize correct results over styling.
- User activation only. Restrict reads and scrolls to the original foreground window. Stop on uncertainty. Never bypass restrictions or include passwords, edits, system UI, other apps or the overlay.
- Local and ephemeral only. No network, analytics, clipboard, capture files, captured text in logs, backups or test reports. Use synthetic fixtures. Mic access only on explicit Voice action, on-device recognition only. Use source visual evidence first. No screen capture without a bounded, permitted, user-initiated local use. No remote adapter without explicit informed opt-in. Only read from explicitly allowed sources after a tap. Use installed offline speech.
- Speeds in the UI, media controls and saved preference are relative to MITA’s 1× pace. Convert to the Android voice rate only once in SpeechQueue. Keep speed taps from restarting speech.
- Test changes with the Gradle wrapper. Check APK signature, permissions and device limitations. Never commit signing material, build artifacts or local SDK paths. Keep installation guidance current.

## V0.2 delivery
Work on `capture-v0.2`. Keep `reader-v0.1-player6` at f8a4218. Preview 1 is version code 11. Code 12 is used by the Player 6 restore build. **Use version code 13 or higher for the next update**, greater than any subsequently shipped build. Preserve the existing dev.mita.reader signing identity. Verify offline tests including `-PuiTests`, merged APK permissions, alignment and signing as described in README and PROGRESS. Do not infer device success from simulations. Track the [phone checklist](docs/DEVICE-CHECK.md) and prioritize the ChatGPT single-answer result, then X and Chrome. Keep the legacy Read from here path available.
