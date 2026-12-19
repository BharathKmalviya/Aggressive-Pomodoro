# Spec Delta

## Purpose

Defines the first public download experience and verifiable release assets for users installing the desktop application on Windows.

## ADDED Requirements

### Requirement: Embedded release notes
The manual update check SHALL expose the latest stable release's version and notes inside the update dialog even when no newer installer is offered. Reading notes SHALL NOT navigate to a browser or require another network request. Notes SHALL be selectable, scrollable, bounded plain text with inert links and HTML. Completion alerts SHALL retain priority.

#### Scenario: Read current or newer release notes
- **WHEN** a successful check returns a current, older, or newer stable release and the user activates VIEW RELEASE NOTES
- **THEN** the dialog shows that release's version and notes without leaving the app, and only newer releases offer an installer

#### Scenario: Missing or excessive notes
- **WHEN** the release body is absent, null, malformed, blank, or exceeds the display limit
- **THEN** valid updates remain available, missing notes receive an explanation, and excessive notes receive a bounded preview with an explicit truncation notice

#### Scenario: Notes during retry and rechecking
- **WHEN** a download is cancelled or fails and is retried
- **THEN** the checked release notes remain available, while a fresh check clears stale metadata and a failed fresh check does not show old notes

### Requirement: User-controlled updates and repository access
About SHALL show the installed version and a link to the public GitHub repository. The app SHALL discover updates automatically at startup and every six hours while running, with a quiet 15-minute retry after discovery fails, and retain manual checks through About. It SHALL compare numeric semantic versions and offer only a newer stable Windows release from this repository. A nonmodal main-window Update available notice SHALL open the existing update dialog without visiting Settings. Automatic discovery SHALL NOT download, install, open a dialog, change timer data or discard an existing offer, active download, verified installer or recoverable download error. Completion and close flows SHALL retain priority. Manual offline, rate-limited, malformed, and missing-asset responses SHALL show a recoverable explanation; automatic failures SHALL remain quiet.

#### Scenario: Check an installed current version
- **WHEN** the latest stable version is no newer than the running app
- **THEN** the app reports it is up to date and offers no downgrade

#### Scenario: Open repository
- **WHEN** the user activates the repository link in About
- **THEN** the fixed public project URL opens in the default browser or a visible browser error is shown

#### Scenario: Automatic update offer
- **WHEN** startup or periodic discovery finds a newer stable Windows release
- **THEN** the main window shows Update available and View Update, without opening a modal or downloading; activating the notice opens the existing update dialog when completion/close priority permits

#### Scenario: Quiet discovery recovery
- **WHEN** automatic discovery fails while offline
- **THEN** the timer remains usable without an error modal and discovery retries after 15 minutes; manual checks retain recoverable error feedback

#### Scenario: Preserve an existing update operation
- **WHEN** an offer, active download, recoverable download error or verified installer already exists at a discovery interval
- **THEN** automatic discovery does not restart checking or discard that state, and installation remains explicit

### Requirement: Verified download and deliberate installation
The update flow SHALL show download progress, support cancellation and retry, validate the exact versioned MSI against its SHA-256 checksum, and reject unexpected download locations or malformed release metadata. Installation SHALL require explicit user confirmation. Before starting the installer, the app SHALL reverify the file, save and back up local state, and keep persistence usable if preparation or launch fails. Windows packages SHALL preserve the published product UpgradeCode.

The download transport SHALL try alternate system-resolved server addresses when one connection fails, retain default HTTPS certificate/hostname verification and manual trusted redirects, and permit cancellation during connection or blocked body reads. The UI SHALL distinguish checksum fetch, connection, byte transfer and verification rather than implying a stalled transfer at 0%. Download errors SHALL provide actionable timeout/DNS/secure-connection feedback without signed URL details, and retry SHALL retain available release notes and metadata.

#### Scenario: One release-server address is unreachable
- **WHEN** the first system-resolved address cannot connect but another address is reachable
- **THEN** the updater tries an alternate route and completes the same trusted, size-and-checksum-verified download

#### Scenario: Cancel a blocked connection or read
- **WHEN** the user cancels while connection setup or a response read is blocked
- **THEN** the active request is cancelled, partial files are removed, no installer is authorized and a fresh retry is available

#### Scenario: Download setup and verification feedback
- **WHEN** the updater is fetching a checksum, connecting, transferring bytes or verifying the complete file
- **THEN** the dialog identifies that stage; setup/verification uses an indeterminate indicator and byte progress represents actual transfer

#### Scenario: Cancel or corrupt download
- **WHEN** the user cancels a download or its size/hash is invalid
- **THEN** partial data cannot be installed and the UI offers a retry

#### Scenario: Install a verified update
- **WHEN** the user confirms installation of a verified newer release
- **THEN** the app saves and backs up its local state and exits, Windows Installer shows only progress and any permission prompt, and the app reopens

#### Scenario: Installer changes while the app closes
- **WHEN** the downloaded installer no longer matches its verified checksum after the app exits
- **THEN** it is not run and the previous app reopens

#### Scenario: Installation is cancelled or fails
- **WHEN** the user declines the permission prompt or Windows Installer fails
- **THEN** the previous app reopens with its session intact

#### Scenario: Install preparation fails
- **WHEN** saving, backup, checksum verification, or installer launch fails
- **THEN** the app stays open, explains the failure, and preserves timer and persistence operation

### Requirement: Windows release artifacts
Each public Windows release SHALL provide a versioned installer that includes the runtime needed to launch the application, a checksum file for the installer, release notes, and clear download and installation instructions. Users SHALL NOT need to install a separate Java runtime.

#### Scenario: Clean Windows installation
- **WHEN** a user installs a published Windows release on a supported clean Windows system
- **THEN** the app launches without a separate Java installation and reports the release version

#### Scenario: Trimmed bundled runtime
- **WHEN** the installer is built
- **THEN** it bundles only the Java modules the application needs, uses high cabinet compression, and the release verifies launch and HTTPS update download on that runtime before publication

#### Scenario: Verify download
- **WHEN** a user compares the installer to its published checksum
- **THEN** the checksum file identifies the exact versioned installer and allows integrity verification

### Requirement: Release validation
The release process SHALL build and check the application and its installer on Windows before publishing, and SHALL keep release assets tied to an immutable version tag. An unsuccessful validation SHALL prevent publication.

#### Scenario: Packaging failure
- **WHEN** the Windows package job fails
- **THEN** no release with that version is published as a successful downloadable release

### Requirement: Version-driven publication
A push to `main` SHALL check the application version and publish a Windows release when that version has no existing tag or release, after all release validation succeeds. A push without a new version SHALL not publish another release. The published tag SHALL identify the commit that passed validation.

#### Scenario: New version on main
- **WHEN** `main` contains a new semantic version and its release checks pass
- **THEN** a matching `vMAJOR.MINOR.PATCH` release appears with the MSI, checksum, MIT License, and that version's notes

#### Scenario: Ordinary push
- **WHEN** a push to `main` retains an already published version
- **THEN** no new tag or release is created

#### Scenario: Conflicting tag
- **WHEN** the version tag already exists without a matching published release
- **THEN** automation stops rather than moving that tag to a different commit

### Requirement: Clear platform scope
The public project documentation SHALL identify Windows as the first supported download platform and describe source-build support separately from tested release support.

#### Scenario: Non-Windows visitor
- **WHEN** a visitor reads the download instructions from macOS or Linux
- **THEN** the page states that no native package is currently published for that platform

### Requirement: Clear MIT terms
The repository, public release assets, and Windows installer SHALL include the MIT License with its copyright notice. Documentation SHALL identify the project as open source and state that the license permits commercial use when its notice condition is followed.

#### Scenario: Commercial user reviews terms
- **WHEN** a prospective commercial user reads the repository or release page
- **THEN** they can identify the MIT permission to use the software commercially and the obligation to retain the copyright and permission notices
