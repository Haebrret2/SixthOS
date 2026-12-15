# SixthOS 3.4 · handoff to Gemini / Carbon

Base `Haebrret2/SixthOS` at `8e18d49` (v3.3). Work branch `codex/sixthos-3.4`. Preserve any local changes in your checkout. Use the entire branch in order.

## Acquire the changes

Check for the remote branch first. If it is missing, use the enclosed bundle from the extracted handoff directory. This reads a local Git archive into the existing SixthOS repository and opens a new worktree, leaving your current checkout intact. Substitute the actual path to the bundle.

```sh
git bundle verify "/path/to/SixthOS-v3.4.bundle"
git fetch "/path/to/SixthOS-v3.4.bundle" refs/heads/codex/sixthos-3.4
git worktree add -b carbon/review-sixthos-3.4 ../SixthOS-review FETCH_HEAD
cd ../SixthOS-review
git log --oneline 8e18d49..HEAD
git diff --check 8e18d49 HEAD
```

If the Codex branch does not yet exist on GitHub, publish the reviewed commits to it from the review worktree with a normal push. Check the remote head. Keep main and all other work intact. Avoid force pushes.

```sh
git push origin HEAD:refs/heads/codex/sixthos-3.4
git ls-remote --heads origin codex/sixthos-3.4
```

## Changes in order

- `0869d68` · v3.4, versionCode 9. Removed Windows-only Gradle temp and home overrides. Kept the existing local debug key when present at `.sdk-cache/user-home/.android/debug.keystore` in the project root.
- `85b8353` · StateEngine, StudyHistory, DayReplanner, CurriculumPlan, persistence, alarms and clock. An elapsed window is unrecorded. Only explicit completion or a retrospective confirmation counts. A clock tick never advances through a free interval. Intentional completion or skip can still advance immediately. Undo restores the previous timer and shift. Tier changes cap remaining work without restarting it. Study goals use A 3×90, B 2×75 or C 1×45. Explicit replanning respects fixed school, 15-minute buffers between planned study blocks, intentional skips and 21:30 bedtime. Workout remains a time slot.
- `1e3408a` · Arabic single-focus view, goal segments, compact day header, dial, pause, action layout, RTL counters, optional queue, seven-day review, weekly chart, alarm preview and shared controls. Preserve the large touch targets and Arabic wrapping on the 360dp screen. No list of missed work on the focus screen.
- `f03064a` · Curriculum, dated monthly exams, estimated capacity, explicit video bookmarks and backup controls. A bookmark is an absolute video minute. It reduces remaining time without completing a lecture. Separate completion requires the subject confirmation. Known exam days reserve review time. Capacity is an optional estimate over whole days from tomorrow up to the day before the fixed mid-year date.
- `dc02945` · JVM tests plus optional Robolectric API 35 tests under `app/src/androidQa`.

## State and alarm contracts

Study review covers today and six preceding days, only for elapsed study windows with a record. A dash means no observed study outcome. Skipping is a separate choice. Confirmation requests paper work where required, awards 60 points once and can be undone. It grants no saved minutes, fabricated finish time or lecture credit. Older all-station records retain their original fields. Streak pillars accrue independently unless a relapse is recorded. Exam review stays isolated if the mode changes during that review.

Keep all JSON additions defaulted. Preserve `sixth_os_v1.json`, the external app-specific mirror `sixth_os_auto_backup.json`, task IDs and legacy workout state. Both files use AtomicFile, with a serialized latest-state write and mirror recovery. The mirror can disappear on uninstall. Export an independent JSON backup first.

AlarmReconciler is shared by receiver and UI. It claims due events once, accepts up to 90 seconds of lateness, combines simultaneous alerts and never backfills old rings. Muting a timer still lets the notification expire. Alarm preview cannot cancel a real ring. The XOS floating card stays native WindowManager and is owned by RingService. NetworkClock uses a single monotonic sample, boot identity and Baghdad time.

## Finish locally

1. Use JDK 17, Gradle 8.9 and Android SDK 35. Run `gradle testDebugUnitTest lintDebug assembleDebug --no-daemon` and `gradle -PandroidQa=true testDebugUnitTest --no-daemon` (Robolectric needs Maven Central on first use). Build release using the original signing environment. The CI workflow and portable PowerShell helper still need a naming and test-step refresh.
2. Confirm the app package `com.sixthos.app` and compare SHA-256 signer digests with `apksigner verify --print-certs` on the installed v3.3 APK and your new APK. A clean worktree does not inherit ignored keys. Use the original workstation signing identity privately. Do not upload a key, uninstall the app or clear its data to resolve a mismatch.
3. On X6860, Android 15 XOS, 1080×2436, 480dpi, font scale 1.30, verify the Arabic dial, bottom actions, full-screen focus, keyboard, date picker and sheet scrolling. Check start/end and 50/10 alerts over another app and on a locked screen, immediate stop, 10-second shutoff, muted notifications, reboot, idle and offline recovery. Test real notification permission, exact scheduling, overlays, battery settings and full-screen intent access.
4. Replay a no-touch school day. At 12:45 expect free time, at 14:25 the second block, at 15:15 a break, at 17:30 a rescue block and at night no automatic study credit. Confirm an earlier block with paper work, then undo, and verify the curriculum is unchanged. Import a copy of the real v3.3 backup into an isolated test installation before updating the phone.
5. Check the actual exam dates and syllabus with the owner before changing Seed. Keep the daily surface calm. Put future refinements in separate commits and share the branch or PR URL after remote verification.

The host checks and rendered samples do not establish physical XOS behavior. No production APK or signing material is included.
