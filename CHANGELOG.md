# Changelog

Everything added, changed or removed in PhotoWright, newest first.
Versions follow major.minor.patch.

## [0.2.0] - 2027-01-02

### Added
- **Cut out.** Paint roughly over a person or a thing, and its edge is found for you. Make the background see-through, blurred, grey or any of
  15 colours. If something is missing or too much, paint over that part with Keep or Leave out.

### Changed
- **A new About page** with the real icons of the Plainwright apps, Open for the ones on your phone, What's new, and Report a problem.
- **Heal is now Remove,** and takes away much more: also large things in front of a pattern, such as bricks or grass. It works out what was behind
  them, where it used to cover them with one other piece of the photo. Photos you healed with 0.1.0 stay as they are.
- This part is written in Rust. The saved photo gets the same as you saw on the screen, with detail for its full size.
- The picture on the home page always shows the last change.

### Good to know
- Cut out goes by colour and edges, and doesn't know what a person is. Hair, and a jumper in the colour of the wall, need a few more strokes.
- A see-through background is saved as a PNG.

### Permissions
- None, as before.

## [0.1.0] - 2026-12-28

The first test release. The APK on the Releases page is signed and has a SHA-256 checksum next to it.

### Added
- **Your work,** a home page with every photo and collage you worked on, the last one first. All of it is kept by itself after every change:
  tap a picture to go on where you stopped, with everything still changeable.
- **Heal.** Paint over a spot, a wire or something small, and a matching piece of the photo covers it. Zoom in with two fingers for the small ones.
- **Text** in six kinds of letters and 15 colours, on a box if you like. Move it with a finger, size and turn it with two.
- **Borders,** round corners, and filling up to a square for places that cut everything else.
- **Collages** of 2 to 9 photos, with several layouts for each number, six page shapes, and space and corners as you like them.
- A new first screen.
- Two fingers zoom into the photo, a double tap zooms in and out, and a finger held on it shows the photo as it was.

### Changed
- Selected buttons, sheets and menus are in PhotoWright's own colours.
- The tools are a row of icons at the bottom, with one slider right under the photo. The photo has more room, and editing is always on a dark
  screen.
- Back goes one step at a time: first the picked text, then the tool, then the photo. A photo opened from the gallery goes back to the gallery.

### Good to know
- Photos you work on are copied into the app, so that your work stays when a photo is deleted from the gallery. Deleting a work frees that
  space again.

### Permissions
- None, as before.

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
