# Aggressive Pomodoro

Aggressive Pomodoro is a Windows desktop focus timer built with Kotlin and Compose Multiplatform. Commit to one outcome, finish the block, and take the break. An assertive timer, a multi-pulse alarm, and persistent completion reminders keep phase changes hard to miss.

**Downloads:** [v0.3.12 release](https://github.com/BharathKmalviya/Aggressive-Pomodoro/releases/tag/v0.3.12) includes the Windows installer, checksum, and license. Windows is the only packaged target at present.

Version 0.3.12 fixes a silent first button click and occasional silent alarms by keeping the audio device awake while you use the app and just before an alarm, and makes running, paused and not-started states obvious by color, icon and border. The window title also shows the state and time.

Version 0.3.11 removes the installer's setup pages. **Update & Restart** shows only a progress bar and the Windows permission prompt, then reopens the app; automatic reopening applies to updates started from 0.3.11 or later.

Version 0.3.10 makes the Windows installer about a third smaller by bundling only the Java modules the app uses and compressing harder. App behavior is unchanged.

Version 0.3.9 fixes the timer resuming and alarms sounding while Windows 11 is locked. The corrected lock check was verified on a real lock; the long-lock scenario on the installed release is listed in [Testing](docs/TESTING.md).

Version 0.3.8 removes the Acknowledge popup and repeat reminders when automatic start is on: a finished phase sounds once and the next one starts. It passed the automated Windows release gates with all 167 tests; manual acceptance of this change remains pending in [Testing](docs/TESTING.md).

Version 0.3.7 adds default-on pause when Windows is locked, automatic resume only for lock-paused timers, and an option to keep counting instead. Completion sound and desktop alerts wait until the desktop is available. It passed automated Windows build, all 166 tests, packaging, clean installation/launch, second-launch activation acknowledgement, upgrade preservation and a full download/reverification through the packaged updater code. The public MSI/checksum/license assets were independently downloaded and verified. Automatic update discovery and direct tray Exit from v0.3.6 remain available. Native lock/unlock, secure-screen/RDP/sleep, audio, keyboard/scaling and earlier acceptance remains pending in [Testing](docs/TESTING.md).

## Screenshots

The Windows app in v0.3.12, captured from the installed app with sample tasks and history in an isolated demo profile (your real data is never touched). Dialog screenshots are cropped for readability.

A short screen recording shows start, pause, resume, Settings, Reports, and About:

<video src="https://github.com/BharathKmalviya/Aggressive-Pomodoro/raw/main/docs/images/demo.mp4" controls muted width="720">
  Your viewer cannot play the video inline. <a href="docs/images/demo.mp4">Open docs/images/demo.mp4</a>.
</video>

Not started: grey timer and a neutral "Ready to commit" banner. The window title also shows the state and time.

![Not-started focus timer beside the local task list](docs/images/not-started.png)

Running: red border, filled indicator and a pause control. The task earning the block is shown under "This block".

![Running focus timer with a red border and Pause Focus button](docs/images/running.png)

Paused: amber timer and an explicit "Paused - clock stopped" banner.

![Paused focus timer in amber with Get Back To Work button](docs/images/paused.png)

Duration rules, lock behavior, reminders, independent sound controls, and alarm preview:

![Settings with duration rules, completion reminders and Test Focus Alarm](docs/images/settings.png)

Reports cover today and the previous six days:

![Proof of work report for the last seven days](docs/images/reports.png)

About shows the installed version and the GitHub repository link:

![About with version 0.3.12, the GitHub repository, and Check for Updates](docs/images/about.png)

A manual check confirms the installed release is current:

![Update check showing installed and latest version 0.3.12](docs/images/update-check.png)

## Features

- Focus, short break, and long break phases. The default schedule is 25 / 5 / 15 minutes, with a long break after four completed focus blocks. Durations and transition behavior are configurable.
- Start, pause, resume, reset, and skip controls. With automatic transitions (default), a finished phase sounds once and the next one starts with no popup to acknowledge. Disable them when each next phase should wait for confirmation; that completion alert stays until acknowledged.
- **Save rules** refreshes an unstarted block immediately. Running and paused blocks keep their remaining time; **Reset Block** reloads the latest saved duration for focus or either break. Saved preferences survive restart, including repair of stale unstarted durations from older versions. Fixed in v0.3.1.
- Aggressive reminders are enabled by default and apply to alerts that need review (confirmation mode, or two completions that built up unattended): they repeat the alarm and request taskbar attention every ten seconds until reviewed. Disable reminders or completion sound independently in Settings; mute an alarm directly in its completion dialog. Use the alarm previews in Settings even when automatic completion sound is muted.
- High-contrast focus and break screens, direct phase instructions, an explicit paused state, and final-minute urgency. Reset/skip confirms before discarding running or paused progress, and confirmations expire when their phase ends.
- Local tasks with estimated focus blocks. A completed focus block is credited to the task selected when that block began; skipped blocks receive no credit.
- The timer distinguishes the task earning the current block from the task selected for the next one. Deleting the captured task preserves the timer and other saved work; marking it done still credits its completed block.
- Today's completed blocks and focused minutes, plus a report covering the current day and previous six calendar days. Reports use planned focus duration and the local date at completion.
- Original three-pulse completion sounds: an ascending chord when focus finishes and a sharper return-to-work cue when either break finishes. Version 0.3.2 adds all nine supplied sounds to **Settings → Focus completion sound / Break completion sound**, with separate saved choices and **TEST FOCUS ALARM / TEST BREAK ALARM** previews. Previews use your unsaved choice even when sound is muted; **Save Rules** keeps it across restarts, while Cancel discards edits and stops playback. Both break types share the break sound.
- Independent completion and button-click sounds, including a bundled [Kenney CC0 interface click](https://kenney.nl/assets/interface-sounds) that works offline. Alarm playback does not overlap, rapid click cues are throttled, and unavailable audio shows a visible explanation while the timer keeps working. Asset provenance is recorded in [sound credits](desktopApp/resources/sounds/README.md).
- Supplied alarm cues play for up to eight seconds per attempt, including reminders, and work offline. The original phase alarms remain the default. Source-input provenance and optional regeneration commands are in [sounds/README.md](sounds/README.md); normal builds need no audio conversion tools.
- Short phase-color transitions, status/instruction entrances, smooth elapsed progress, and a single final-minute emphasis. Countdown numbers and control positions stay immediate; **Settings → Reduce motion** disables custom motion and is saved across restarts.
- Version 0.3.6 automatically finds newer stable Windows releases and shows **Update available → View Update** in the main window. **About → Check for updates** remains available for an immediate manual check. Download with progress/cancel, then confirm **Update & Restart** to verify the installer, save and back up your session, install with only a progress bar, and reopen the app. Windows may ask for permission once. About also links directly to the GitHub repository.
- Version 0.3.5 fixes downloads stuck at 0% when one GitHub download-server address is unreachable. Connection/checksum/transfer/verification have distinct feedback, blocked requests can be cancelled, and **Download Again** retries a failed transfer. If an older updater cannot download the fix, obtain the MSI from the release page once, explicitly **Exit** the app and install it manually; your saved work is preserved. See [updater acceptance checks](docs/TESTING.md#updater-connection-correction-checks--2026-10-09).
- After checking, **View release notes** shows the latest stable release's notes inside the update dialog, even when you're up to date. Notes are selectable and scrollable; viewing them does not open GitHub. Added in v0.3.1.

By default, the window's **Close** button (or Alt+F4) offers **Run in background**, **Exit**, and **Cancel**, in every timer state. Background mode keeps the timer, alarms, and saving active; reopen using the launcher or the tray icon's **Open Aggressive Pomodoro** action. In v0.3.6, tray **Exit** saves and closes directly without another close-choice dialog. If the tray is unavailable, **Minimize** keeps the app reachable from the taskbar. A background completion attempts a tray notification and retains its alert for when you reopen.

Version 0.3.3 expands the tray menu with live phase/time/status, today's completed blocks and minutes, **Start/Pause/Resume**, confirmed **Reset current block... / Skip current phase...**, saved **Alarm sound / Repeat completion reminders** checkboxes, and **Reports / Settings / About / Check for updates** shortcuts. Hover the icon for timer status. Pending completions offer **Review completed phase...**; Reset/Skip restores the timer's confirmation, and secondary shortcuts open the same app window. An existing update shows **View update...** without restarting its check/download or installing anything. Native labels use supported ASCII punctuation; v0.3.6 uses the plain **Exit** label for its direct action. See [tray acceptance checks](docs/TESTING.md#expanded-tray-menu-checks--2026-10-09) for manual verification.

Version 0.3.3 also adds **Remember my choice** to the close dialog. Check it and choose Background/Minimize or Exit to use that action on later X/Alt+F4 requests. Cancel, Escape and dismissing the dialog never save. Change this through **Settings → When closing the window → Ask every time / Run in background / Exit the app → Save Rules**. Existing profiles default to Ask every time. Saved Background minimizes if the tray is unavailable; saved Exit waits for saving and stops alarms. Tray Exit saves and closes directly without changing the saved window-close preference, and relaunch always opens the app visibly. See [saved close checks](docs/TESTING.md#saved-close-choice-checks--2026-10-09).

Version 0.3.4 lets you reopen the existing app through its launcher, desktop or Start-menu shortcut, including while it is hidden or minimized; a normal second launch no longer shows Already running or starts another timer. It also corrects the disabled-looking tray while a close choice is open: tray actions cancel that uncommitted chooser and continue without remembering a choice. Timer status opens the app; today's totals open Reports. **Timer options** groups Reset/Skip, **Alerts** groups the saved sound/reminder checkboxes, and **Run in background** hides the window directly. Saving, installation and save errors have explanatory labels; **Keep app open** explicitly recovers from a failed exit save. Pending completions still require review before conflicting actions. See [tray and launcher correction checks](docs/TESTING.md#tray-usability-correction-checks--2026-10-09).

The timer continues while the window is minimized or running in the tray. Explicit **Exit** saves and stops the application; it cannot alert after exiting, and it does not block other applications.

## Run from source

Use Windows with JDK 21 available on `PATH`. The checked-in Kotlin Toolchain wrapper downloads its pinned build tool and dependencies on first use. In PowerShell, from the repository root:

```powershell
.\kotlin.bat build
.\kotlin.bat test
.\kotlin.bat run -m desktopApp
```

Updater regressions cover both a refused first address and a connection that remains stalled while another address succeeds. Windows CI and new-version releases require these tests plus a full download and checksum verification through the packaged updater, helping prevent the v0.3.3 connection failure from returning. See [Testing](docs/TESTING.md#future-release-regression-guard--2026-10-09) for evidence and remaining native checks.

## Build a Windows package

The packaging script runs the build and tests, creates an app image with a bundled Java runtime, and checks that its process launches:

```powershell
.\scripts\package-windows.ps1
```

To create an MSI and `SHA256SUMS.txt`, install WiX 3.14.1 and put `candle.exe` and `light.exe` on `PATH`, then run:

```powershell
.\scripts\package-windows.ps1 -Msi
```

Output is written to `build/distribution/artifacts/`. Packaging does not publish a release. See the [release procedure](docs/RELEASING.md) for versioning, installer acceptance, and publication gates.

Obtain the MSI, checksum file, and MIT License from [GitHub Releases](https://github.com/BharathKmalviya/Aggressive-Pomodoro/releases). Compare the MSI's SHA-256 with `SHA256SUMS.txt` before installing. The installer is unsigned and may prompt a Windows publisher warning. No macOS or Linux native package is provided.

## Data and recovery

Version 0.3.7 adds **Settings → Pause timer when Windows is locked**, enabled by default for new and existing profiles. Focus and break timers pause when Windows locks or the desktop becomes unavailable, then resume from the same remaining time when you return. Timers paused manually stay paused. Turn this option off and **Save Rules** to keep counting while locked with the existing transition limits. **Cancel** discards an unsaved choice. Lock pause and its automatic-resume reason survive restart; older builds may drop these optional fields and leave that timer paused until manually resumed.

Lock handling also covers user switching, secure screens (such as Ctrl+Alt+Delete or secure UAC), and disconnected Remote Desktop sessions. Alarms, previews, click sounds and desktop notifications wait until the desktop is available in either timer mode. On return, a pending completion restores the same window and alerts once; enabled reminders resume after ten seconds. Muted sound stays muted. Returning without a pending completion leaves a background window hidden. Sleep uses existing elapsed-time recovery unless the timer was already paused; the app cannot play while the computer is asleep or after Exit. Turning only the display off does not count as a lock. Session-detection failure shows a warning and retries, pausing the timer when the saved lock option is enabled. These changes require the pending Windows checks in [Testing](docs/TESTING.md).

On Windows, the application stores its timer state, settings, tasks, and daily totals in `%APPDATA%\AggressivePomodoro\session.properties`. Changes are saved without blocking the UI. After a restart, an expired phase is completed once; missed cycles are not backfilled. If the saved file cannot be read, the application starts a fresh focus session and shows a recovery message. See [Architecture](docs/ARCHITECTURE.md) for the persistence and clock rules.

Version 0.2.0 migrates older snapshots to format 3. Close the app and back up the saved file before upgrading if you may downgrade: v0.1.0 cannot read the new format, so restore the pre-upgrade backup before launching it again.

Version 0.3.0 keeps snapshot format 3 and adds an optional saved Reduce motion preference. v0.2.0 can read the same session/tasks/history and ignores that extra preference. Back up the saved file before either upgrading or rolling back.

Version 0.3.2 keeps format 3 and adds optional focus/break sound choices. Earlier format-3 builds can read timer/tasks/history but may drop those choices when saving. Choose explicit **Exit** from the close prompt before backing up or upgrading.

Version 0.3.3 keeps format 3 and adds an optional saved window-close choice. Missing or unknown values keep Ask every time without discarding other data. Earlier builds ignore and may drop the choice when saving; back up your profile before upgrading or rolling back.

Only one instance can use the saved state at a time. The application has no account, telemetry, or cloud sync.

Version 0.3.6 checks GitHub release metadata automatically at startup and every six hours, with a quiet 15-minute retry after an offline check. The main window shows an **Update available** banner with **View Update**; downloads and installation still require your action. They do not send tasks, history, or timer data. Verified downloads are kept under `%APPDATA%\AggressivePomodoro\updates`; installation creates a uniquely named snapshot backup under `backups`. The Windows installer stays interactive, and you reopen the app after it finishes. If you restart before installing, download again so the current process can verify the installer.

## Project documentation

| Document | Contents |
| --- | --- |
| [Architecture](docs/ARCHITECTURE.md) | Module boundaries, timer rules, clocks, and persistence |
| [Windows acceptance checks](docs/TESTING.md) | Manual scenarios for UI, sound, recovery, and lifecycle behavior |
| [Release procedure](docs/RELEASING.md) | Packaging, checksums, CI gates, and publication |
| [Changelog](CHANGELOG.md) | Version history |
| [Contributing](CONTRIBUTING.md) | Issue, pull request, testing, and copyright guidance |
| [Community conduct](CODE_OF_CONDUCT.md) | Participation and reporting expectations |
| [Security policy](SECURITY.md) | Private vulnerability reporting |

## License

Aggressive Pomodoro is open source under the [MIT License](LICENSE). Copyright (c) 2026 Bharath Malviya. The license permits use, modification, and distribution, including commercial use, provided its notice is retained.

Third-party sound recordings retain their applicable licenses; see the bundled [sound credits](desktopApp/resources/sounds/README.md).

The updater's OkHttp/Okio libraries and the current source's JNA Windows integration retain their Apache 2.0 license and [attribution](desktopApp/resources/licenses/NOTICE.txt), bundled in the app. JNA's native libffi license is included separately.
