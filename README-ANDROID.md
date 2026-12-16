# Pipe Dream on Android

Android port of [Pipe Dream](https://github.com/john-sparwasser/pipe-dream) —
the open-source (MIT) Super Mario World level editor by John Sparwasser that
aims for Lunar Magic feature parity and round-trip compatibility with
Lunar-Magic-edited ROMs. Full upstream editor code is in `src/` (see
`LICENSE`); the Android head is in `android/`.

## What the port does

- Avalonia.Android single-view head compiling the whole upstream `src/` tree
  (.NET 10, Avalonia 11.3, arm64 APK, min Android 7.0).
- Dialog windows (83 `ShowDialog` call sites) are hosted as modal overlay
  cards in the main view (`src/ui/Dialogs.cs`), since Android has no OS
  windows. On desktop the same code path delegates to real `ShowDialog`.
- File pickers use Android's storage access framework; picked files are
  copied into the app's external files dir
  (`Android/data/de.frozican.pipedream/files/imports`), projects/exports
  live under `.../files/projects` — visible in a file manager.

## Honest limitations

- **Use a US SMW ROM.** Pipe Dream assumes the US ROM layout; a Japanese ROM
  parses but renders wrong (verified headless: level tiles come out magenta).
- Not yet tested on a real device by us — APK builds and is signed, first
  on-device run is the real test. Touch input goes through Avalonia's pointer
  events; some hover/right-click editor gestures may be awkward or missing.
- Save/export pickers write into the app files dir (see above), not back
  into the exact SAF document picked.
- Asar-based custom blocks/sprites/music insertion needs the native Asar
  library, which is not bundled for Android — those managers will report it
  missing. Core level/Map16/GFX/overworld editing does not need it.
- Upstream is pre-release: overworld/title/credits editing incomplete
  upstream, expect sharp edges, keep ROM backups.

## Build

```
dotnet workload install android
dotnet build android/PipeDream.Android.csproj -c Release
```

CI (`.github/workflows/build.yml`, maintained via the GitHub web UI) builds
the APK on push and publishes it as a release.
