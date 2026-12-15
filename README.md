# Android SMW Editor

A Lunar-Magic-style Super Mario World level editor for Android — an original
clone written from scratch. Lunar Magic is closed-source; there is no
original repo/code to port, so this implements the SMW ROM formats directly.
Load your own SMW ROM, edit levels on your phone, test-play them, and export
a patched ROM, IPS or BPS patch.

## Features (v0.2)
- Load SMW ROM (.smc/.sfc, JP/US layout, copier header tolerated)
- **Real tile rendering**: LC_LZ1 (JP) / LC_LZ2 (US/LM) GFX decompression,
  3bpp/4bpp tile decode, vanilla palette assembly decoded from the game's
  LoadPalette routine, Map16 definitions, LM custom palettes and LM
  extended-Map16 ladder reading
- Level list (all 512 slots, named where known)
- Visual editor: pinch zoom, scroll, screen separators, grid
- **All standard objects 0x01-0x3F** by category + direct Map16 placement
  (LM objects 0x22/0x23), **all sprites 0x00-0xFF** with names/categories
- **Layer 1 / Layer 2 editing** (Layer 2 objects; BG-tilemap layers are
  detected and left untouched)
- **Level header editor**: FG/BG GFX (tileset), sprite GFX, FG/BG/sprite
  palettes, back color, music, timer, level mode, item memory, vertical
  scroll, sprite memory, entrance/midway screen
- **Palette editor**: all 256 CGRAM colors shown; vanilla-table colors
  (rows 0-15, colors 2-7) editable and written back
- **Map16 editor**: any page, per-tile TL/BL/TR/BR word editing, acts-like
  display; vanilla tiles (<0x200) written back in place
- **Overworld**: level list with initial OW flags, open level, edit flags
- **Secondary entrances**: all 512, destination/screen/X/Y/action editing
- **ExGFX import**: .bin file, LC_LZ2-compressed, inserted into free space
  with LM pointer table ($0FF600, slots 0x80-0xFF)
- Place by tap, drag to size, erase, undo/redo
- Test play in the bundled snes9x libretro core with on-screen gamepad
- Export patched ROM (.smc), **IPS** or **BPS** patch (checksum fixed,
  level data in free space, pointers updated)
- Hamburger menu, app icon, German/English UI switch

## Honest limitations vs Lunar Magic
- Tileset-specific Map16 page-1 assembly is approximated (shared/vanilla
  tiles render correctly; some tileset tiles may show wrong graphics).
  Object -> Map16 expansion covers common families (rectangles, pipes,
  ground/ledge, midway/goal, direct Map16); slopes/nets/diagonals and
  tileset-specific objects use placeholder tiles.
- No sprite graphics rendering yet (sprites are labeled markers).
- Overworld is a level/flags editor, not a tilemap/path/event editor.
- No ExAnimation, custom music insertion, ASM patches, GPS/PIXI-style
  custom blocks/sprites, or Layer 3 editing.
- Custom per-level palettes are read (LM ROMs) but palette edits write the
  shared vanilla tables, affecting all levels using them.
- Map16 edits >= 0x200 need an LM Map16 table already in the ROM.
- ExGFX insertion needs free space and an LM-style ROM for the pointer
  table to be used by the game; no Super GFX Bypass record editing yet.
- Vertical levels may display oddly; horizontal levels are the target.

## Build
GitHub Actions builds the APK and creates a release on push to `main`.
Locally: `./fetch-core.sh` then Gradle `assembleDebug`, or
`./build-apk-manual.sh` with the manual toolchain.

Supply your own ROM — none is included.
