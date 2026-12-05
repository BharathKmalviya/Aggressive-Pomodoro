# Spec Delta

## Purpose

Defines how phase completion gets the user's attention and how the next phase starts, including unattended and muted desktop conditions.

## ADDED Requirements

### Requirement: Unavailable Windows desktop
The application SHALL preserve timer progress, pending completions and earned credit while Windows is locked, its input desktop is unavailable, or the app's Remote Desktop session is disconnected. The saved lock pause preference SHALL determine whether a running timer pauses (default) or continues with bounded unattended transitions. It SHALL suspend completion/reminder/preview/click sound, tray completion notifications and taskbar attention during these conditions, invalidating queued/opening playback and stopping active audio when detected. It SHALL sample availability off the UI thread before timer checks and recheck before audio starts. Failed session queries SHALL suspend these effects, retain visual completion state, show an explanation and retry automatically. Windows startup SHALL withhold effects until availability is confirmed.

#### Scenario: Completion while locked or disconnected
- **WHEN** a phase completes while Windows is locked or its RDP session is disconnected with the lock pause preference disabled
- **THEN** the event and earned credit are saved, existing transition limits apply, and no sound, attention or tray completion notification is attempted

#### Scenario: Return with pending completions
- **WHEN** a previously unavailable desktop becomes available with pending completions
- **THEN** elapsed time is reconciled before effects resume, the same window restores for review, one alert uses the first pending event and saved sound choice, and subsequent enabled reminders wait ten seconds without replaying missed intervals

#### Scenario: Lock during playback or unavailable probe
- **WHEN** Windows becomes unavailable during an active or opening sound, or a session query fails
- **THEN** active audio stops when detected, late playback is invalidated, timer progress continues, and query failure feedback clears when probing recovers

#### Scenario: Return without pending completions
- **WHEN** the desktop returns with no pending completion
- **THEN** the app does not sound or restore a background window, follows the saved lock pause policy for running/automatically paused phases, and preserves manual pauses

### Requirement: Saved alarm selection and unsaved preview
Settings SHALL offer the original phase alarm and all nine owner-supplied offline cues for separate focus-complete and break-complete choices. Both break types SHALL use the break choice. Preview SHALL play the current unsaved selection without changing saved settings or timer state, including when sound is muted. Save SHALL persist selections across restart; Cancel SHALL discard edits and stop preview. Missing/unknown stored choices SHALL fall back independently without losing other data. Immediate, restored and reminder playback SHALL select by completed event phase. Changing saved choices SHALL invalidate stale playback. Bundled cues SHALL be bounded to eight seconds, loaded off the UI thread and recover from decode failure with the original alarm and visible feedback.

#### Scenario: Choose and preview before saving
- **WHEN** the user selects a supplied focus or break cue and previews it before Save Rules
- **THEN** that choice plays once, while saved selections and timer progress remain unchanged until Save Rules

#### Scenario: Save and restart
- **WHEN** separate focus and break cues are saved and the app restarts
- **THEN** the same choices are selected and the completed event uses its phase's saved cue, including both break types and background reminders

#### Scenario: Unknown selection or broken resource
- **WHEN** a sound ID is missing/unknown or its bundled resource cannot be decoded
- **THEN** the original phase alarm is used, valid timer/tasks/history are preserved, and resource failures display an explanation

### Requirement: Distinct offline sounds and bounded lifetime
The app SHALL use bundled licensed button feedback and distinct focus-complete and break-complete sounds selected from the completed event. Settings SHALL preview both without changing timer or sound preferences. Preview SHALL stop when Settings closes or a completion takes priority. Mute, acknowledgement, disabled click feedback, and shutdown SHALL invalidate corresponding queued/opening playback. Stale callbacks SHALL NOT clear newer playback. Cleanup SHALL be idempotent and safe on audio callback threads.

#### Scenario: Break completes with a queued focus alert
- **WHEN** a break completes before the focus alert is reviewed
- **THEN** its immediate sound identifies break completion; subsequent reminders identify the first pending event

#### Scenario: Dismiss during delayed preview open
- **WHEN** Settings closes while preview is opening an audio device
- **THEN** the late clip is released without starting or overwriting feedback

#### Scenario: Disable clicks during device open
- **WHEN** click sound is disabled while a prior click is queued or opening
- **THEN** the stale click cannot start and future interactions remain silent

### Requirement: Persistent aggressive reminders
The application SHALL default to aggressive reminders that repeat attention and enabled completion sound every ten seconds while a completion remains pending. Reminders SHALL NOT add completion events or task/history credit. Users SHALL be able to disable reminders independently of sound, mute directly from an alert, and preview the completion alarm. Playback failures SHALL leave visible feedback and preserve timer operation.

#### Scenario: Unacknowledged completion
- **WHEN** a pending completion remains unacknowledged for ten seconds
- **THEN** the app attempts one reminder, keeps the same event queue, and stops reminders after the queue is acknowledged

#### Scenario: Delayed checks and restored alerts
- **WHEN** a check is delayed beyond several reminder intervals or a saved pending event is restored
- **THEN** the app makes at most one immediate alert attempt without replaying missed reminders

#### Scenario: Muted persistent alert
- **WHEN** the user mutes the completion alarm from its dialog
- **THEN** current playback stops, later reminders remain visual only, and the saved sound preference is disabled

### Requirement: Phase-completion alert
The application SHALL show a clearly labeled completion dialog for every focus or break phase that ends and needs user review. In automatic mode on an available desktop it SHALL instead deliver one alert and dismiss the event without a dialog or repeat reminders. It SHALL play an audible cue when sound is enabled and request desktop attention when the window is hidden or unfocused. The dialog SHALL remain discoverable until acknowledged, even when system notification or sound delivery is unavailable.

#### Scenario: Focus ends in background
- **WHEN** a focus phase ends while the window is minimized or hidden in the notification area
- **THEN** the application requests desktop attention or a tray notification, attempts the enabled sound, and presents its retained focus-complete dialog when the same window is viewed, without forcing foreground focus

#### Scenario: Sound unavailable
- **WHEN** sound is disabled or the audio device cannot play the cue
- **THEN** the visual dialog still appears and the timer transition still follows the selected setting

### Requirement: Configurable transition mode
The application SHALL offer an automatic mode, enabled by default, and a confirmation mode. In automatic mode the next phase SHALL start at completion with one alert and no dialog to acknowledge. In confirmation mode the next phase SHALL remain idle until the user confirms start from the dialog. This preference SHALL apply to both focus-to-break and break-to-focus transitions.

#### Scenario: Automatic focus-to-break transition
- **WHEN** a focus phase ends with automatic mode enabled
- **THEN** the next break begins immediately, one alert sounds and no dialog is displayed

#### Scenario: Confirmation mode
- **WHEN** a break ends with confirmation mode enabled
- **THEN** the next focus phase remains idle until the user starts it from the break-complete dialog

### Requirement: Bounded unattended progression
The application SHALL avoid unbounded automatic cycles while completions cannot be delivered because the desktop is unavailable. If the automatically started phase also ends before acknowledgement, the application SHALL stop at its completion, retain both completion events for review, and wait for acknowledgement before starting another phase.

#### Scenario: Unattended short break ends
- **WHEN** an automatic short break ends while its preceding focus-complete dialog is still unacknowledged
- **THEN** no new focus timer starts, both completions remain visible to the user, and acknowledging them allows the next focus phase to start according to the selected mode

### Requirement: No duplicate alert on redraw
Each completed phase SHALL generate one completion event and one logical dialog entry, regardless of recomposition, minimize/restore, or repeated timer checks.

#### Scenario: Repeated expiration checks
- **WHEN** multiple timer checks observe the same expired phase
- **THEN** the user receives one logical completion event for that phase

### Requirement: Sound preference
The application SHALL allow the audible cue to be enabled or disabled independently of dialog alerts and SHALL preserve that preference across restarts.

#### Scenario: Disable sound
- **WHEN** the user disables sound and a phase ends
- **THEN** no application cue is played and the completion dialog still appears

### Requirement: Independent button feedback
The application SHALL offer optional short audio feedback for timer and task controls independently of the phase-completion cue. Muting button feedback SHALL not mute completion sound or suppress a visual alert.

#### Scenario: Button clicks disabled
- **WHEN** the user disables button-click sound and starts or pauses a timer
- **THEN** those controls act normally without a click sound, while the completion-sound setting remains unchanged
