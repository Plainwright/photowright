# Changelog

Everything added, changed or removed in PhotoWright, newest first.
Versions follow major.minor.patch.

## [0.0.5] - 2026-12-28

### Added
- Share asks for a size, as Save copy does.
- A size of your own: type the width, and the height follows.

### Permissions
- None, as before.

## [0.0.4] - 2026-12-28

### Fixed
- With the phone on its side, the photo was squeezed into a strip. The tools now stand next to it.

### Changed
- The tabs stay where they are when you go from one to the next, and are easier to read.
- The slider for straightening fills from the middle.
- Save copy only asks for a size when the photo is large enough for there to be a choice.
- Screen readers say the number a slider stands at.

## [0.0.3] - 2026-12-27

### Added
- Ten filters, each shown on your own photo, with a slider for how strong it is.
- Adjust: brightness, contrast, colour, warmth, fade and vignette.
- Hold the photo to see it as it was.
- Save copy asks for a size: full, or smaller for sending, with the pixels it will have.

### Permissions
- None, as before.

## [0.0.2] - 2026-12-27

### Added
- Open a photo with Android's own photo picker, or share it to PhotoWright from the gallery.
- Crop: drag the corners, the sides or the whole box, free or held to a shape such as 1:1, 4:5 or 16:9.
- Rotate: straighten by tenths of a degree without empty corners, turn by quarters, and flip.
- Undo and redo.
- Save copy: at full size, into Pictures/PhotoWright. The photo you opened is never changed. Or share it straight away.
- docs/FEEL.md: how PhotoWright should feel to people coming from Photoshop Express and Picsart, written clean-room.

### Good to know
- A saved copy doesn't carry the original's date, place or camera details.

### Permissions
- None, as in 0.0.1.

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
