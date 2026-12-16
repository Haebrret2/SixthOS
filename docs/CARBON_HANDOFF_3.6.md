# SixthOS 3.6 · Carbon engineering handoff

## Integration path

Review `codex/sixthos-3.6` at its current remote head. Package `com.sixthos.app` is unchanged. The new app version is 3.6, version code 11. The owner deferred renaming. The starting point was `06043191590d8e7d0687a16a25f8f0910973554a` on the still-open 3.5 draft (#2). Main was `05f7b81` (v3.4) at review time. This branch includes all eight 3.5 commits. Compare against `0604319` to see only this iteration. If integrating from v3.4, review this branch as the combined change. Avoid applying the 3.5 changes twice. No merge, tag, release or device installation was performed.

Use a new worktree if there are local edits or another agent is using the original checkout. For an existing 3.6 worktree, check its status before updating it.

```sh
git fetch origin refs/heads/codex/sixthos-3.6
git worktree add -b carbon/review-sixthos-3.6 ../SixthOS-review-36 FETCH_HEAD
cd ../SixthOS-review-36
git merge-base --is-ancestor 0604319 HEAD
git diff --check 0604319 HEAD
git log --oneline 0604319..HEAD
```

Read [3.5 migration and scheduling notes](CARBON_HANDOFF_3.5.md) for the one-time term transition, date-scoped plans, alarm overrides, capacity calculation, bookmarks, exam isolation and the full set of cancellation cases. Preserve the original private workstation signing identity, Windows atomic save fallback, XOS overlay and exact alarm behavior.

## What the owner is optimizing for

The owner wants to get back to studying with less hesitation, especially on a disrupted day. The success condition is a student who can put the phone down and make progress. Retaining a single station, a single cue and an explicit way to report completed work takes priority over extra widgets. No telemetry, random rewards, loss penalties, social comparison, extra alarms or compulsory daily check-ins were added. The existing four relapse-only pillars, time-only workout and A/B/C day tiers keep their behavior. The benefit for this student is a hypothesis to evaluate on the phone.

| Commit | Review area |
| --- | --- |
| `5d37395` | Optional cue in tomorrow's editor, soft five-minute start, timestamp provenance, weekly calculations and compatibility tests |
| `e8d0593` | FocusStage, PrecisionDial, MarshScene, palette, day controls, breaks and reduced continuous animation |
| `ac61038` | Live study feedback, weekly constellation, distinct dates for time observations, separate habits view |
| `ad687a6` | Bookmark-aware syllabus, clock face, evening closure, rewards switch, privacy and alarm regression tests |
| `f260db7` and documentation | Repeatable API 35 render and touch check, 17 examples, README and this handoff |

## Start, study and return

- `domain/StudyCompanion.kt` checks the exact visible timer, date, active progress, study category, mode, pause and remaining time. `begin` accepts an unpaused full study block with more than five minutes remaining. It only sets `ActiveTimer.firstFiveEndMs`. The five-minute estimate is a product choice and has no extra XP value.
- `ui/AppActions.beginFirstFive` leaves the existing AlarmManager schedule intact on success. `PrecisionDial` and the mini timer in `AppRoot` draw the short interval first. They reinitialize their ticker on a changed intro or pause. The clock then uses the original boundary automatically. Crossing five minutes produces no sound, notification, mandatory question, expiry, lecture advancement or second tap. Restoring an app snapshot after this point shows the real remaining time.
- `StateEngine.togglePauseTimer` shifts the visual end on resume, bounded by the real deadline. Explicit mode switches clear the intro. The existing 15-minute spark changes the actual deadline and keeps the full deadline for switching back. Pomodoro keeps its own work and break boundaries. The notification and alarm service use the real timer throughout.
- The completion button stays on the same side when the five-minute button becomes the focus shortcut. Keep that separation to avoid accidental completion on rapid taps. Paper confirmation, lecture reporting and skip undo remain separate decisions. Switching on “احفظ فترات الراحة” in today's schedule still controls whether early completion pulls the next task forward.
- The station may open automatically. Only a confirmed study result counts as study. With an untouched phone a past window becomes EXPIRED. The student can report or undo an away result for today and the previous six days. A report updates study credit without changing lecture position or inventing a time. Separate pre-existing pillar XP can still change at midnight.
- `StudyCompanion.win` is called after a valid live study completion. A level increase has priority, then meeting the goal, returning to an earlier missed schedule, the first study block, or another block. The brief banner is pointer-free and waits for any linked lecture sheet to close. It is ephemeral and cannot issue XP. The quiet switch in Settings hides points, the level card and completion messages while retaining progress and weekly records.
- At day end, show the first actual time tomorrow with a direct link to planning. The large overnight countdown has been removed. A remaining rescue opportunity is still limited by bedtime. No forced catch-up is offered after the cutoff.

## Data boundaries and recovery

Every addition has a default. Keep the original `sixth_os_v1.json`, automatic mirror and external export flow. The same backup privacy rules apply to a personal first step. No new network recipient, permission or analytics library was introduced.

| Field | Default | Lifetime and meaning |
| --- | --- | --- |
| `DayPlan.firstSteps` | Empty map | One optional personal instruction per enabled study slot. Save trims whitespace, caps the cue at 72 UTF-16 units, and strips unknown, disabled and non-study keys. The one-day plan rolls over normally. |
| `ActiveTimer.firstFiveEndMs` | null | Absolute Baghdad-clock epoch for a display interval within the current timer. Persistence supports process restart. It is deliberately absent from alarm boundaries. |
| `StudyBlockRecord.completionMinute` | null | Local minute of a live explicit completion on that date. Historical and away records with no reliable time stay null. |
| `AppState.showStudyRewards` | true | Presentation preference, preserved across day changes and JSON round trips. |

`TomorrowPlanner` groups adjacent cue edits into one undo operation and leaves the editor scrollable above the keyboard. The student's own cue takes precedence over a generic subject hint. A conflicting linked subject suppresses the old cue. An unspecified subject can still use the custom cue after linking. Exam review takes priority over personal cues. Keep the text out of notification labels, services, logs, alarm keys and overlay windows.

`StudyCompanion.week` derives the last seven dates ending today, using the same study snapshot as rollover. Only confirmed study can light a day. A study day counts once even when several blocks were completed. Gold uses the day's adaptive goal, including a single rescue block. “أيام العودة” counts dates with an earlier expired or skipped study slot followed by a confirmed later slot in schedule order. This says nothing about why the earlier slot went unrecorded. A retrospective correction can change that count. Legacy records without a study denominator cannot be reconstructed and contribute no invented results. The original detailed bars and correction controls are accessible through the history sheet.

The time suggestion groups live confirmations by Baghdad minute, before 12:00, from 12:00 to 16:59 and from 17:00. A period counts at most once per date. It needs three distinct dates and a unique lead. Ties, automatic starts, manual reports and unknown times cannot manufacture a recommendation. This describes when the student confirmed completion. It does not measure attention, time spent, academic ability or sleep. No suggestion changes the planner automatically.

## UI and rendering

- `ui/components/MarshScene.kt` draws an Iraqi marsh with date palms, a mashhoof, birds, reeds, light and reflections. The sky follows Baghdad hour, with dawn 05–08, day 09–15, dusk 16–18 and night otherwise. The illustration is static in a separate graphics layer. `PrecisionDial` uses a 500 ms isolated ticker, includes the Pomodoro boundary callback and the real end callback, and removes the perpetual breathing animation. Keep the timer readable over all four palettes.
- `FocusStage` retains linked lecture titles, position and manual linking outside review. The short default titles affect display only. `StudyWin` and `WeekSky` use the same star motif. In “عاداتك” the two tabs have separate scroll positions. Pillars, absence counters, reading and security logs are in “العادات والغياب”.
- `CurriculumScreen` uses a drawn book, per-subject icons and a segment for each lecture. A partial fill uses the user's bookmark. The percentage uses recorded video minutes divided by the minutes in the current visible scope, rounded down. The completed-lecture count stays separate. The “الوقت المتبقي وسعة الجدول” row reveals the remaining video duration, estimated handwritten work and tier capacity. Existing scope rules still apply.
- `StudyArt.AlarmDial` shows the same next occurrence as the digital Baghdad display. It does not schedule anything. Alert duration, overlay permissions, exact alarms, school and sleep boundaries remain in the existing scheduling path.
- Retain IBM Plex Sans Arabic, RTL, includeFontPadding and the 1.12 application font cap for a 1.30 system setting. Longer labels wrap. The stage and secondary pages can scroll on a short viewport. Avoid single-line truncation on Arabic actions.

## Reproducible checks

Use JDK 17, Gradle 8.9, compile SDK 35 and Android build tools 34. The optional host tests use Robolectric API 35. The new visual suite in `f260db7` is opt-in and excluded from production APKs.

```sh
gradle -PandroidQa=true :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease --no-daemon
gradle -PvisualQa=true :app:testDebugUnitTest --tests '*FocusPreviewTest'
gradle -PvisualQa=true :app:testDebugUnitTest
```

The local standard suite passed 90 tests, including the six existing Android host tests. `StudyCompanionTest` adds 11 cases to 3.5. The combined run with the optional native Compose test passed 91 with zero failed, errored or skipped tests. The test drives the five-minute button by a synthetic pointer event at the target density and asserts a visible-interval timestamp, unchanged block deadline and zero XP. It also drives the planner row, habits switch and capacity disclosure for visual review. PNGs are for human review. There is no automated pixel-matching threshold.

Find full-size frames in `app/build/reports/focus-previews/` and the 17 resized examples in [docs/previews/3.6](previews/3.6). The source is `app/src/visualQa/java/com/sixthos/app/FocusPreviewTest.kt`. It anchors the clock inside the Robolectric sandbox and uses synthetic, nonpersonal fixtures. The host clock status may read “محلي” and highlight missing permissions because there is no live XOS or NTP session. The root views use 1080×2436. Individual content areas use 1080×2076. A changed button location can legitimately require a corresponding touch-target update after inspecting a rendered frame.

Debug assembled and passed `apksigner verify` locally. Lint reported zero errors and the same three warnings as 3.5. Target 34 requires a compatibility pass before upgrading the target, the battery exemption needs policy review before any Play distribution, and the v26 icon directory can be consolidated separately. Check the latest GitHub workflow run for the actual head SHA. It runs the standard suite, lint and both APK builds and stores artifacts by commit. Keep CI signing material separate from the installed signing identity.

## Carbon's physical-device pass

1. On the Infinix Zero 40 X6860, export JSON to user-controlled storage outside the app before any install. Build with the existing private workstation key using the configured `signingKeystorePath` or existing SDK cache. Compare APK certificate SHA-256 values with the installed app using `apksigner verify --print-certs`. Only perform an in-place update when they match and version code 11 is suitable. Do not uninstall, clear data, commit a key or put a personal backup in Git. A key from a fresh CI runner is generally different.
2. On Android 15 XOS, 480 dpi, 360dp, 1.30 system text and 120 Hz, check curved edges, navigation insets, the Arabic keyboard, long lecture titles and a two-line cue. Expand an enabled study row in tomorrow's editor, type a cue, undo, save, reopen and cross Baghdad midnight. Repeat with a cancelled slot and review mode.
3. Tap the five-minute option once and twice. Pause for a minute, resume, lock the phone, bring it back after the five minutes and reopen after process death. Expect the original alarm schedule subject to the existing explicit pause rules. Test an explicit switch to 50/10 and 15-minute mode separately. Check the mini timer and full-screen focus dialog.
4. Leave the phone untouched through a block. Expect no study XP, no auto-completed lecture and no fabricated completion time. Report study with the correct paper confirmation, then undo. Check the week, goal, XP and station. Ensure the last six days plus today are available as before. Confirm quiet mode survives overnight.
5. Complete a real science block, verify paper gating, save a partial lecture, then switch between selected chapters and all lectures. Confirm the weekly star, the bookmark fill and the count of completed lectures agree with the user's choices. Re-enable exam review and verify curriculum isolation.
6. Verify start and end ringing over another app, the locked display, immediate stop, ten-second timeout, notification controls and XOS battery management. Check the absence of any alert at the five-minute boundary. Inspect the original and mirror after reopening, without exposing either file externally.
7. After several ordinary school days, ask whether starting felt easier, whether returning after a missed slot felt natural and whether the feedback was useful. Adjust prompts only from the student's experience. Measure scroll smoothness, battery and alarm reliability on the device before claiming those outcomes. A host render cannot establish sustained 120 Hz or behavioral effectiveness.
