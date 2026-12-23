[English](README.md) | [Español](README.es.md)

# CowDrums Desktop (Windows & Linux) + VST3

The **Windows & Linux** desktop edition of **CowDrums** — a minimalist SoundFont (`.sf2`) drum machine, bass workstation, and native **VST3 plugin** built with **Kotlin + Compose Multiplatform Desktop** and **JUCE 8**.

**Latest version:** `v1.1.35`

## Download

Get the latest release (supports in-app auto-updates) from [GitHub Releases](https://github.com/OmgItsThecow/CowDrums-Desktop/releases/latest):

| Platform | Artifact | Notes |
| --- | --- | --- |
| **Windows** | `CowDrums-Desktop-X.X.X-Windows.msi` | Desktop installer with bundled `CowDrums.vst3` |
| **Linux** | `CowDrums-Desktop-X.X.X-Linux.deb` | Debian package with bundled `CowDrums.vst3` |
| **Windows (VST3)** | `CowDrums-VST3-X.X.X-Windows.zip` | Standalone native `CowDrums.vst3` plugin |
| **Linux (VST3)** | `CowDrums-VST3-X.X.X-Linux.zip` | Standalone native `CowDrums.vst3` plugin |

## Features

- **95 Ready-to-Play Drum Presets (285 Patterns)** organized in a 2-tier **Genre → Subcategory** browser:
  - **Rock** (`Classic & Hard`, `Indie Rock`, `Post-Punk`, `Punk & Grunge`, `Metal`)
  - **Indie & Pop** (`Indie Pop`, `Dream Pop`, `Synthwave`, `New Wave`, `Pop & Disco`)
  - **Electronic** (`Techno`, `Psytrance`, `Trance`, `House`, `DnB & Bass`)
  - **Rap & Hip-Hop** (`Rap & Boom-Bap`, `Trap & Drill`, `Phonk & Bounce`, `Lo-Fi`)
  - **Reggae & Ska** (`Reggae & Dub`, `Ska`, `Ska Fusion`)
  - **Funk & R&B**, **Jazz & Blues**, **Latin**, **Odd Time** (`5/4`, `7/8`, `6/8`)
- **Real Studio SoundFont Built-In (GeneralUser GS)** + **Custom `.sf2` Loader**:
  - 10 real studio drum kits (`Standard Studio`, `Live Room Rock`, `Power Rock & Metal`, `Jazz Acoustic`, `Jazz Brush`, `Orchestral`, `TR-808 / 909`, `Club Dance`, `Electronic`, `Standard 2 / Latin`) + `Lo-Fi Warm`.
  - 8 real studio bass presets (`32. Acoustic Bass` through `39. Synth Bass 2`) with expressive hold-to-sustain release, touch velocity, and beat-synced attack on the built-in piano keyboard.
- **Bundled Native VST3 Plugin (`CowDrums.vst3`, Windows & Linux)**:
  - Built with **JUCE 8 + TinySoundFont** in [vst3/](vst3/), embedding all **95 presets** and the **GeneralUser GS** SoundFont directly into the plugin binary.
  - Supports **DAW Host Sync** (tempo + playhead), **live MIDI input** (GM percussion), **Main A / Var B / Fill / Auto-Fill 4B**, custom `.sf2` loading, and full DAW project state save/restore.
  - Bundled inside both the Windows `.msi` and Linux `.deb` installers — open CowDrums Desktop and click **`⋮ → Install VST3 Plugin to DAW`** to install `CowDrums.vst3` into `~/.vst3` (Linux) or `%LOCALAPPDATA%\Programs\Common\VST3` (Windows) in one click.
- **MIDI & Bluetooth LE**:
  - Desktop MIDI and Windows WinRT BLE MIDI support with compact BLE dialog, auto-mapped transport buttons, and profiles for M-VAVE **SMC-PAD**, **SMK-37 Pro**, and **SMK-25 Mini**.
- **Configurable Perform View & Adaptive Audio**:
  - Configurable pad grid layouts and simplified pad settings popup (1-tap all-kits category sound dropdown & velocity slider).
  - Automatic low-RAM detection and adaptive audio degradation.
- **Desktop Keyboard Shortcuts**:
  - `Space` — Play / Stop
  - `F` — Trigger Drum Fill
  - `1`–`9` — Trigger Drum Pads
- **WAV & Standard MIDI Export**: Offline-render any pattern to 44.1 kHz stereo `.wav` or GM Channel 10 `.mid`.
- **Cross-Platform Persistence & Localization**: Custom presets, songs, and imported `.sf2` SoundFonts are stored in `~/.cowdrums/` on both Windows and Linux. Includes English/Spanish UI and in-app auto-updater.

## Tech Stack

- **Desktop App**: Kotlin 2.0.21, Compose Multiplatform Desktop 1.7.0, Gradle 8.8, JDK 21
- **VST3 Plugin**: C++17, JUCE 8, TinySoundFont, CMake 3.22+

## Run or Build Locally

Requires **JDK 21**, **Gradle 8.8+**, and **CMake 3.22+ / C++17** (for VST3):

```bash
# 1. Build the native VST3 plugin (Linux or Windows)
cmake -B vst3/build -S vst3 -DCMAKE_BUILD_TYPE=Release
cmake --build vst3/build --target CowDrumsVST3_VST3 --config Release

# 2. Run the Desktop app
gradle run

# 3. Run unit tests
gradle test

# 4. Build native installer (.deb on Linux, .msi on Windows) with CowDrums.vst3 bundled
gradle packageDistributionForCurrentOS
```

Prebuilt installers and standalone VST3 bundles are built automatically on every push to `main` via [GitHub Actions](https://github.com/OmgItsThecow/CowDrums-Desktop/actions).

---

Part of the [Cow Music Suite](https://omgitsthecow.github.io).
