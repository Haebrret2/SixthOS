# SixthOS 3.4 · handoff to Gemini / Carbon

Base `Haebrret2/SixthOS` at `8e18d49` (v3.3). Work branch `codex/sixthos-3.4`. Preserve any local changes in your checkout. Use the entire branch in order.

## Acquire the changes

The commits are on GitHub. From the existing repository, use a separate worktree so any current Antigravity or Carbon changes remain intact.

```sh
git fetch origin refs/heads/codex/sixthos-3.4
git worktree add -b carbon/review-sixthos-3.4 ../SixthOS-review FETCH_HEAD
cd ../SixthOS-review
git log --oneline 8e18d49..HEAD
git diff --check 8e18d49 HEAD
```

## Verification from this pass

- 62 tests passed at the final Kotlin revision `866ae4d`, including six Android 15 host integration tests. Zero failures, errors or skips. The suite compares cold opens with minute-by-minute synchronization, exercises both templates and all tiers, and simulates 60 days of mixed actions.
- A corrupt internal JSON recovered from the mirror. After a burst of 30 writes followed by an import, both files held the imported state. Notification tests checked paper confirmation, stale timer identity and suppressed notifications.
- The earlier v3.4 pass built a debug APK and verified its signature locally. Rebuild both variants after the follow-up commits. Package `com.sixthos.app`, versionCode 9. The build uses a cloud debug identity. It is unsuitable for updating the actual phone until signer digests match.
- Android Lint completed with zero errors on the earlier pass. Run it again on the final tree. The remaining warnings include dependency versions, target SDK 34 and the XOS battery exemption. Physical-device validation and the final signed release belong to the next pass.
- [Visual samples](../README.md) are Compose renders with demo data at 360dp and system font scale 1.30. The daily screenshot includes navigation. The others show the content area.

## Changes in order

- `0869d68` · v3.4, versionCode 9. Removed Windows-only Gradle temp and home overrides. Kept the existing local debug key when present at `.sdk-cache/user-home/.android/debug.keystore` in the project root.
- `85b8353` · StateEngine, StudyHistory, DayReplanner, CurriculumPlan, persistence, alarms and clock. An elapsed window is unrecorded. Only explicit completion or a retrospective confirmation counts. A clock tick never advances through a free interval. Intentional completion or skip can still advance immediately. Undo restores the previous timer and shift. Tier changes cap remaining work without restarting it. Study goals use A 3×90, B 2×75 or C 1×45. Explicit replanning respects fixed school, 15-minute buffers between planned study blocks, intentional skips and 21:30 bedtime. Workout remains a time slot.
- `1e3408a` · Arabic single-focus view, goal segments, compact day header, dial, pause, action layout, RTL counters, optional queue, seven-day review, weekly chart, alarm preview and shared controls. Preserve the large touch targets and Arabic wrapping on the 360dp screen. No list of missed work on the focus screen.
- `f03064a` · Curriculum, dated monthly exams, estimated capacity, explicit video bookmarks and backup controls. A bookmark is an absolute video minute. It reduces remaining time without completing a lecture. Separate completion requires the subject confirmation. Known exam days reserve review time. Capacity is an optional estimate over whole days from tomorrow up to the day before the fixed mid-year date.
- `dc02945` · JVM tests plus optional Robolectric API 35 tests under `app/src/androidQa`.

## Follow-up commits to review individually

| Commit | Entry point | Effect |
| --- | --- | --- |
| `b1e3416` | `ui/today/DaySchedule.kt`, `StateEngine.afterExplicitAction` | Persistent optional scheduled breaks and safe same-day undo from the agenda, including a notification skip |
| `b9c2661` | `domain/MistakeReview.kt`, `ui/curriculum/MistakePractice.kt` | One question at a time, voluntary recall and explicit grading, subject filtering and keyboard-safe form |
| `abf1ac6` | `data/LocalStateFiles.kt`, `Repository.kt`, `ui/settings/SaveStatusPanel.kt` | Choose the newest valid local copy, display partial failures and retry the current state |
| `866ae4d` | `StateEngine.acceptsTimerAction`, `AppActions.editVisibleTimer` | Reject late actions, keep the end event available to the receiver, invalidate a stale paper confirmation |
| `b4443c5` | `build-apk-portable.ps1` | Correct extraction names, install build tools 34 and 35, stop on build or signature errors |

The owner studies away from the phone. Treat an untouched window as unknown. Keep the main screen on one decision. Do not add a backlog, missed-task penalties, meal reminders or workout instructions. The workout is one time slot for an external app. Keep the four relapse-only pillars independent of study. Preserve the Arabic syllabus scope and stable lecture IDs.

## Trace one day before modifying the engine

1. `NetworkClock` supplies Baghdad time. `Repository.update` rolls the date before applying a synchronous transformation. Avoid state changes outside this path. A backward date correction cannot roll the day twice.
2. `StateEngine.todayTasks` resolves the template, tier, review labels and planned starts. `scheduledTasks` filters additional study windows after the goal is covered. The stage, alarm selection and automatic start need to agree. Friday and Saturday are weekends in AUTO.
3. School template uses w2, w4, w6, w8, w10 and w14. School w4 is fixed at 07:35–12:15. Weekend uses h2, h4, h6, h9 and h13. Preserve IDs for JSON, alarms and references. The school day has six entries including school itself.
4. In AUTO a missed study block normally lowers A to B. Without completed study, two missed blocks or reaching 18:00 selects C. A completed rescue keeps the goal at one. C hides optional stations while retaining school, running and completed tasks. Manual tiers override AUTO for the day.
5. `syncWithClock` opens only a current window and uses its real end even for late entry. `EXPIRED` preserves uncertainty. `SKIPPED` requires a deliberate action. `DONE` requires a live confirmation or an eligible retrospective report. Starting an alarm or stopping its sound proves nothing about studying.
6. An explicit completion or skip can advance immediately by default. With `keepScheduledBreaks=true` the engine reconciles actual time instead. A student can still start early. Undo checks the skipped item, launched timer and launched progress before restoring the earlier timer, target, next progress and shift. It must never erase a newly linked lecture or a revised timer.
7. `DayReplanner.replan` is opt-in. Keep fixed school, intentional skips, a 15-minute gap between planned study blocks and the 21:30 cutoff. At 20:45:00 a final 45-minute block still fits. At 20:45:01 it does not. Avoid re-planning an already re-planned or paused timer.
8. For a Monday with no touches, expect w2 unrecorded by 07:00, school at 07:35, free time at 12:45, w6 at 14:25 ending 15:15, then w10 at 17:30 ending 18:15. At night observe zero study XP, no lecture completion and a dash for unobserved outcomes. A fresh launch and minute-by-minute updates must agree on the active station and deadline.

## State and alarm contracts

Study review covers today and six preceding days, only for elapsed study windows with a record. A dash means no observed study outcome. Skipping is a separate choice. Confirmation requests paper work where required, awards 60 points once and can be undone. It grants no saved minutes, fabricated finish time or lecture credit. Older all-station records retain their original fields. Streak pillars accrue independently unless a relapse is recorded. Exam review stays isolated if the mode changes during that review.

Keep all JSON additions defaulted. Preserve `sixth_os_v1.json`, the external app-specific mirror `sixth_os_auto_backup.json`, task IDs and legacy workout state. Both files use AtomicFile, with a serialized latest-state write and mirror recovery. The mirror can disappear on uninstall. Export an independent JSON backup first.

AlarmReconciler is shared by receiver and UI. It claims due events once, accepts up to 90 seconds of lateness, combines simultaneous alerts and never backfills old rings. Muting a timer still lets the notification expire. Alarm preview cannot cancel a real ring. The XOS floating card stays native WindowManager and is owned by RingService. NetworkClock uses a single monotonic sample, boot identity and Baghdad time.

## Finish locally

1. Use JDK 17, Gradle 8.9 and Android SDK 35. Run `gradle testDebugUnitTest lintDebug assembleDebug --no-daemon` and `gradle -PandroidQa=true testDebugUnitTest --no-daemon` (Robolectric needs Maven Central on first use). Build release using the original signing environment. The portable Windows script now checks native exit codes, tests, lint, build output and the APK certificate. Its syntax was parsed on Linux. Run it on Windows for actual verification. The existing GitHub workflow still names v3.3 and only builds APKs on main/master or manual dispatch.
2. Confirm the app package `com.sixthos.app` and compare SHA-256 signer digests with `apksigner verify --print-certs` on the installed v3.3 APK and your new APK. A clean worktree does not inherit ignored keys. Use the original workstation signing identity privately. Do not upload a key, uninstall the app or clear its data to resolve a mismatch.
3. On X6860, Android 15 XOS, 1080×2436, 480dpi, font scale 1.30, verify the Arabic dial, bottom actions, full-screen focus, keyboard, date picker and sheet scrolling. Check start/end and 50/10 alerts over another app and on a locked screen, immediate stop, 10-second shutoff, muted notifications, reboot, idle and offline recovery. Test real notification permission, exact scheduling, overlays, battery settings and full-screen intent access.
4. Replay a no-touch school day. At 12:45 expect free time, at 14:25 the second block, at 15:15 a break, at 17:30 a rescue block and at night no automatic study credit. Confirm an earlier block with paper work, then undo, and verify the curriculum is unchanged. Import a copy of the real v3.3 backup into an isolated test installation before updating the phone.
5. Check the actual exam dates and syllabus with the owner before changing Seed. Keep the daily surface calm. Put future refinements in separate commits and share the branch or PR URL after remote verification.

The host checks and rendered samples do not establish physical XOS behavior. No production APK or signing material is included.

## Data migration and failure handling

All code paths below are relative to `app/src/main/java/com/sixthos/app`. Read the model defaults before adding fields. Preserve compatibility with old exports and the existing package name.

| Type | Added fields and defaults | Meaning |
| --- | --- | --- |
| AppState | `keepScheduledBreaks=false`, `skipCheckpoint=null` | Break preference persists across days. Undo expires at rollover. |
| TaskProgress | `confirmedAway=false`, `goalAtCompletion=null`, `reviewSubject=null`, `plannedStartMin=null` | Reversible manual credit, stable earned target, exam isolation and re-planned start |
| ActiveTimer | `fullBlockEndMs=null` | Restore the full deadline when leaving MICRO_15. Respect extension, school and sleep limits. |
| DayRecord | `studyGoal=null`, `studyBlocks=[]` | Legacy aggregates remain readable. The chart never invents a study denominator from them. |
| LectureProgress | `positionMin=0` | Absolute minute within the video. A value at or beyond the duration cannot complete the lecture. |
| MistakeItem | `lastReviewDate=null`, `nextReviewDate=null`, `reviewStep=0` | Old unmastered cards are eligible. Grading uses local calendar dates. |
| StreakState | `beforeRelapse=null`, `beforeRelapseOverall=null` | Restore individual and overall counts on undo. |

- `StudyHistory.archive` retains up to 120 daily records. Only today and six prior calendar dates are editable, only for recorded expired study windows. A report adds 60 XP once. Undo reverses it. A past-day report leaves today's points and live timer alone. Streak rollover separately grants 40 XP per eligible clean day with a 60-day catch-up cap. An increase in total XP alone is insufficient evidence of study.
- `MistakeReview.round` selects up to three eligible cards from the visible subject filter, ordered by due or creation date then ID. Reveal and dismiss have no grading effect. Correct recall schedules 1, 3, 7, then 14 days, capped at 14. Retry schedules tomorrow and resets the step. Already rated, changed, deleted, mastered and previous-day snapshots are rejected. Only the owner toggles mastery. Reopening clears the old interval. No alarm, XP or curriculum write belongs in this feature.
- `LocalStateFiles` reads both AtomicFile copies on startup. Each local save embeds the same top-level `_localRevision` in both copies. A higher valid revision wins even with less XP or an older file timestamp. Internal wins ties including legacy revision zero. Manual export omits this marker. Import does not get to choose the local revision. Corrupt files are copied aside when possible. Neither local file protects against uninstall.
- In Settings read the last save result. BOTH means both writes succeeded. INTERNAL_ONLY and MIRROR_ONLY mean one copy needs repair. FAILED means export the current in-memory state before closing. Retry re-reads the external directory and writes the latest snapshot. Reproduce failure only in a test directory. Never damage the owner's files to exercise recovery.

## Alarm and curriculum edge cases

- `AlarmReceiver`, the minute tick and resume share `AlarmScheduler.syncAndScheduleAll`. It claims due keys before delivering. Dispatch is separate from state transitions. An end is exclusive. A stale tap at 07:00 must leave w2 available for reconciliation and later retrospective confirmation. A paused morning timer may still be valid at 07:34:59 but loses control at school. A stale notification must match the timer URI.
- The clock tries SNTP and HTTPS. Cached samples are restored only on the same boot and under 48 hours old. With no usable sample it falls back to the system clock. Check offline boot and clock correction separately. Exact scheduling uses setAlarmClock when available and an inexact idle fallback otherwise. Test XOS timing on the real phone. Host tests cannot establish OEM wake-up reliability.
- `CurriculumPlan` estimates remaining minutes using subject multipliers and optional Arabic selection. The current mid-year anchor is 2027-01-21 and exam week starts 2027-01-16. Verify those dates with the student. An unfinished undated monthly exam makes the capacity estimate unavailable in exam mode. An in-progress review keeps its saved subject even if exam mode changes.
- Visual samples in the README use simulated Compose content at 480 dpi, RTL and input font scale 1.30. SixthTheme normalizes that value to a maximum of 1.12. Keep IBM Plex Sans Arabic padding and multi-line action labels. The screenshots do not test keyboard insets, physical screen edges, refresh rate or overlay permission.

## Reproduction and remaining work for Carbon

```sh
gradle -PandroidQa=true :app:testDebugUnitTest --no-daemon
gradle :app:lintDebug :app:assembleDebug :app:assembleRelease --no-daemon
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

The final test run compiled the app and passed 56 JVM tests and 6 Android 15 Robolectric tests. The XML reports are generated under `app/build/test-results/testDebugUnitTest`. The class counts are StudyDay 16, Boundary 9, ScheduleInvariants 7, AlarmReconciler 6, CurriculumPlan 5, MistakeReview 5, BreakPolicy 4, DelayedAction 4, AndroidIntegration 3 and StorageIntegration 3. Only the first command was repeated on the final Kotlin revision. The Windows helper received a static syntax check only.

1. First preserve the original installation, backup and signing identity. Both build variants presently use the debug signing config. A valid new APK certificate does not establish that it matches the phone. Compare both SHA-256 digests. Keep keys and personal JSON off GitHub.
2. Run the full build above and a real upgrade rehearsal on an isolated device. Compare lecture IDs, bookmarks, old mistakes, absences, alarms, streaks and exam dates across import, process restart and midnight.
3. Test the X6860 checklist above, including notification skip then undo after reopen, an interrupted 15-minute spark, a muted 50/10 boundary and a question left open across midnight. Record expected and actual events with Baghdad timestamps. Redact private content.
4. Refresh the GitHub Actions version labels and add test and lint checks in a separate reviewed commit. Keep this PR in draft until the owner reviews the device results. Return the tested commit, build results, signer comparison result, phone observations and any remaining risk.
