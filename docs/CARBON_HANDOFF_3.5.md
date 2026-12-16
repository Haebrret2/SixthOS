# SixthOS 3.5 · handoff to Carbon

## Start from the correct version

The base is `05f7b81`, the merged v3.4 tag. Work on `codex/sixthos-3.5`. Package `com.sixthos.app`, versionCode 10, versionName 3.5. Keep your existing checkout and private signing setup intact. If you already have a review worktree, fetch the remote branch and inspect its status before updating it. For a new review directory use the following commands.

```sh
git fetch origin refs/heads/codex/sixthos-3.5
git worktree add -b carbon/review-sixthos-3.5 ../SixthOS-review-35 FETCH_HEAD
cd ../SixthOS-review-35
git diff --check 05f7b81 HEAD
git log --oneline 05f7b81..HEAD
```

Carbon's changes in `6423b1d` and `e85012e` remain the starting point. Preserve the workstation keystore lookup, XOS lock-screen flags, overlay dismissal on the main thread, Windows AtomicFile fallback and CI checks. A clean worktree won't include ignored keys. Use the original workstation keystore privately and verify the installed certificate. Both build types still use the existing debug signing configuration.

## Product decisions

The owner has completed the monthly exams. The request arrived on 15 December 2026 in Baghdad, just before midnight. The requested next day is 16 December 2026. `Seed.MID_YEAR_STUDY_START` records that one personal transition. The planner continues to calculate tomorrow from the current Baghdad day for every edit. The inherited mid-year exam anchor remains 21 January 2027. No subjects, dates or grades were guessed.

The core interaction stays on a single station. Planning, past work and syllabus selection are optional sheets. The owner can explicitly cancel any station for a single date, including school. Cancelling school does not log an absence. The workout remains a time slot for a separate app. The student's four relapse-only pillars remain independent of lecture progress. Never infer study from the amount of time a screen stayed open.

## What changed

| Change | Files and responsibility |
| --- | --- |
| `0244081` | `data/Models.kt`, `data/Seed.kt`, `domain/DayPlanner.kt`, `StateEngine.kt`, `DayReplanner.kt`, `StudyHistory.kt`, `alarm/AlarmScheduler.kt`. Share one date-specific schedule between alerts, rollover, stage, history and recovery. |
| `5e356d4` | `ui/today/TomorrowPlanner.kt`, `DayHeader.kt`, `TodayScreen.kt`, `ui/AppActions.kt`. Timeline, template, switches, subject, 24-hour time picker, undo, reset, save and a discard prompt. |
| `de51bf0` | `domain/LectureGuide.kt`, `ui/today/LecturePicker.kt`. Remove the first-16 limit. Search across eligible lectures, resume bookmarks, estimate a segment and verify the live timer before linking. |
| `7fd837e` | `domain/CurriculumPlan.kt`, `ui/curriculum/MidYearScope.kt`, `CurriculumScreen.kt`, `StudyPlanning.kt`. Choose exam chapters, compare selected and full progress, account for cancelled study time and move monthly exam history below subjects when disabled. |

## Data contract and time boundaries

All new persisted fields are optional on input. Keep `sixth_os_v1.json`, `sixth_os_auto_backup.json`, `_localRevision`, the old task IDs, and every existing lecture ID. Preserve the external export and internal mirror distinction described in [the previous report](CARBON_HANDOFF.md).

- `AppState.todayPlan` and `tomorrowPlan` default to null. `DayPlan` stores an ISO calendar date, a template with AUTO default, disabled IDs, edited start minutes, subject IDs and a one-day nap mute. Unset collections are empty. Times are minutes after midnight in Baghdad. No changes to global alarm overrides are required for a one-day cancellation.
- `AppState.midYearStarted=false` is a one-time migration flag. The first eligible date disables both monthly modes. Existing exam records and any in-progress isolated review retain their data. Deliberately enabling monthly mode again survives later rollovers. Do not force the switch off on every launch.
- `AppState.midYearLectureIds` defaults to an empty set, meaning the entire eligible syllabus. Restricting the visible estimate never removes a bookmark, alters a completion or grants XP. Optional Arabic chapters still respect the original setting. All seven subjects remain accessible in the lecture picker.
- The editor works on a draft. Save compares its date against tomorrow at commit time. Rotating retains the draft. Closing with changes asks before discarding. Switching between a school and holiday template rebuilds the corresponding slots. In-session undo restores the prior draft. Reopening a saved plan lets the owner re-enable individual stations or restore the default.
- The original order and duration are retained. An enabled station cannot overlap the previous enabled station or run past 21:30. School is fixed but removable. Invalid imported time changes fall back to base times while retaining cancellations. Changing a template in today's settings explicitly switches the active template.
- `DayPlanner.project` derives future state without today's timer, tier, shift or outcomes. Rollover consumes a matching dated plan once. A multi-day absence uses that date's plan when reconstructing missing history. Disabled stations never become SKIPPED or EXPIRED records, never enter the replanner and never contribute to the day's denominator. A zero-study day displays no fabricated success.
- `AlarmScheduler` checks the projected template and suppression rules before midnight. No afternoon study means no associated nap alarm. Moving the afternoon block before the nap also suppresses it. Personal recurring alarms remain independent. If tomorrow contains no enabled alerts, the scheduler looks ahead up to a week so later station alarms can wake the app.
- The stage counts down to tomorrow's first enabled station or labels a full rest day. The timeline previews the base plan before the actual day's automatic energy changes. The 18:00 transition must preserve a block already underway when the process is started cold. Compare the timer end, not only the task ID.

## Half-year study workflow

1. Open المنهج and choose حدّد المطلوب. Select individual lectures or a whole subject. The full view remains accessible. Selecting all clears the custom restriction. Estimates count the remaining video minutes, apply the original subject multipliers and exclude unavailable Arabic options.
2. In الآن → جدول الغد, choose a subject for a study slot. When that slot starts, the picker prioritizes its subject and any relevant bookmark. A previously explicit link takes precedence. Search accepts common Arabic letter variants, diacritics and Arabic-Indic digits. The preloaded syllabus contains 50 lectures with optional Arabic enabled.
3. With 51 minutes remaining and a science bookmark at minute 83, the suggested target is 111, from 83 plus floor of 51 divided by 1.8. The limit is the lecture's actual length. Suggestions are informational. The student still manually saves the position or confirms completion. Switching to a science lecture refreshes the paper check. Exam review, expired timers and hidden or completed lectures cannot be linked through the active picker.
4. The capacity estimate covers full days from tomorrow to the day before the configured exam. Tomorrow's cancelled study slots reduce capacity only if that day is already counted. Treat estimates as planning aids. The user decides what the school requires.

## Device checks for the next local pass

- Before updating, export a separate JSON through Settings. Keep the original app installed. Compare the signing certificate SHA-256 of the installed APK and the new APK with `apksigner verify --print-certs`. A valid cloud signature does not establish compatibility. Never upload an APK key or a personal backup.
- On the Infinix Zero 40 X6860, Android 15 XOS, 1080 × 2436, 480 dpi and system font scale 1.30, open the editor. Expand a subject, edit time, scroll, rotate, undo and save. Check fixed school, cancelled workout, conflicting times, disabling the nap and reset. Check the keyboard over the Arabic lecture search. The app normalizes the system font setting in SixthTheme.
- Save a free day with one personal reminder. Close and reopen the app, reboot and check the next alarm. At midnight verify no study XP or absence, no cancelled station alerts and normal scheduling the day after. On an isolated test installation check a cold launch after two days and inspect the seven-day history.
- Test a locked screen, overlay over another app, DND, permission denial, battery restriction, offline clock corrections, ten-second shutdown and immediate stop. Check that editing tomorrow leaves the current timer and end alarm alone. The host environment cannot validate XOS background restrictions.
- Keep subsequent commits separate. Report the exact tested revision, certificate comparison result, device observations and any unexpected alarm time in Baghdad local time. Do not merge or install a different signing identity to work around a mismatch.

[Eight Compose previews and the Arabic user guide](../README.md)

## Verification evidence

`3540bf9` enables the Android host suite in the GitHub workflow, uses read-only repository contents and names artifacts by commit SHA. `bf50ed2` fixes the evening discrepancy exposed by the full cancellation sweep. With only the morning removed, missing the afternoon leaves a 17:30–18:15 rescue. With both earlier study stations deliberately removed, a single planned 17:30–19:00 session keeps its full window across 18:00.

Run on JDK 17, Gradle 8.9, SDK 35, with Android build tools 34 available.

```sh
gradle -PandroidQa=true :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease --no-daemon
apksigner verify --print-certs app/build/outputs/apk/debug/app-debug.apk
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

The final Kotlin revision passed 79 tests with zero failures, errors or skips. This includes 73 JVM tests and six API 35 Robolectric tests. The following new suites add 17 tests to the v3.4 set.

| Suite | Count | Coverage |
| --- | --- | --- |
| DayPlannerTest | 8 | Old JSON and plan round trip, stale midnight edit, no school, nap removal, multi-day history, free-day alarm recovery, holiday override, subject and timing validation, one-time term transition |
| LectureGuideTest | 4 | Full catalogue, Arabic normalization, planned subjects, bookmarks, estimated segments, protected exam and timer states, paper confirmation |
| MidYearPlanTest | 3 | Subset metrics and restoration, priority with full catalogue access, correct capacity when tomorrow is already reserved for review |
| PlannerSweepTest | 2 | All 64 school and 32 holiday cancellation combinations at schedule boundaries plus two explicit evening scenarios |

An additional host-only Compose rendering pass used synthetic data and a simulated Android 15 display at 360dp and system font scale 1.30. A pointer event on the school switch updated the draft to remove only w4. The chapter and timer screenshots use example data. The rendering harness and test outputs stay outside the repository.
