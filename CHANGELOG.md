# Changelog

Everything added, changed or removed in PhotoWright, newest first.
Versions follow major.minor.patch.

## [0.0.1] - 2026-12-26

### Added
- App setup: Kotlin and Jetpack Compose, for Android 9 (API 28) and newer.
- Application ID `app.plainwright.photo`.
- Photo screen with an empty state. Opening a photo comes in the next versions.
- About Plainwright screen, from plainwright-common.
- PhotoWright app icon, including the themed icon on Android 13 and newer.
- Backup rules: edits in progress can move to a new phone directly but are never copied to a cloud account.
- Automatic build and tests on GitHub Actions for every push and pull request.

### Permissions
- None. PhotoWright does not ask for internet access or anything else.
