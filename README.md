# Android SMW Editor

A Lunar-Magic-style Super Mario World level editor for Android — an original
clone written from scratch (no Lunar Magic code or assets). Load your own
SMW ROM, edit levels on your phone, test-play them, and export a patched
ROM or IPS patch.

## Features
- Load SMW ROM (.smc/.sfc, JP/US layout, copier header tolerated)
- Level list (all parseable level slots, named where known)
- Visual editor: objects as colored labeled boxes, sprites as markers,
  screen separators, grid, pinch zoom, scroll
- Palette: Ground, Cement, Muncher, Note/Turn/Coin blocks, Pipe,
  Bullet shooter, Midway, Goal (+ goal tape sprite), Koopa, Red Koopa,
  Goomba, Spiny, Bullet Bill, Piranha, Mushroom, Goal Tape
- Place by tap, drag to size rectangles, erase tool, undo/redo
- Test play: patched ROM runs in the bundled snes9x libretro core
  with on-screen gamepad and sound
- Export patched ROM (.smc) or IPS patch (checksum fixed, level data
  written to free space, pointers updated)
- Hamburger menu, app icon, German/English UI switch

## Honest limitations
- No Map16 graphics rendering yet — objects are shapes + labels, so
  tileset-specific objects may look generic. Placement/saving uses the
  real SMW object/sprite data format.
- No overworld, Map16, palette, music, ASM, or secondary-entrance editing.
- Background (Layer 2) data is left untouched.
- Vertical levels may display oddly; horizontal levels are the target.
- Edited levels need free space in the ROM (stock SMW has some);
  sprite data must fit in bank $07 free space.

## Build
GitHub Actions builds the APK and creates a release on push to `main`.
Locally: `./fetch-core.sh` then Gradle `assembleDebug`, or
`./build-apk-manual.sh` with the manual toolchain.

Supply your own ROM — none is included.
