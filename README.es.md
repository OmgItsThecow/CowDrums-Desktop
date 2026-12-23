[English](README.md) | [Español](README.es.md)

# CowDrums Desktop (Windows & Linux) + VST3

La edición de escritorio para **Windows y Linux** de **CowDrums**: una caja de ritmos SoundFont (`.sf2`) minimalista, estación de bajo y **plugin VST3** nativo construido con **Kotlin + Compose Multiplatform Desktop** y **JUCE 8**.

**Última versión:** `v1.1.35`

## Descarga

Obtén la última versión (con actualizaciones automáticas integradas) en [GitHub Releases](https://github.com/OmgItsThecow/CowDrums-Desktop/releases/latest):

| Plataforma | Artefacto | Notas |
| --- | --- | --- |
| **Windows** | `CowDrums-Desktop-X.X.X-Windows.msi` | Instalador de escritorio con `CowDrums.vst3` incluido |
| **Linux** | `CowDrums-Desktop-X.X.X-Linux.deb` | Paquete Debian con `CowDrums.vst3` incluido |
| **Windows (VST3)** | `CowDrums-VST3-X.X.X-Windows.zip` | Plugin nativo `CowDrums.vst3` independiente |
| **Linux (VST3)** | `CowDrums-VST3-X.X.X-Linux.zip` | Plugin nativo `CowDrums.vst3` independiente |

## Características

- **95 presets de batería listos para tocar (285 patrones)** organizados en un explorador de 2 niveles **Género → Subcategoría**:
  - **Rock** (`Classic & Hard`, `Indie Rock`, `Post-Punk`, `Punk & Grunge`, `Metal`)
  - **Indie & Pop** (`Indie Pop`, `Dream Pop`, `Synthwave`, `New Wave`, `Pop & Disco`)
  - **Electronic** (`Techno`, `Psytrance`, `Trance`, `House`, `DnB & Bass`)
  - **Rap & Hip-Hop** (`Rap & Boom-Bap`, `Trap & Drill`, `Phonk & Bounce`, `Lo-Fi`)
  - **Reggae & Ska** (`Reggae & Dub`, `Ska`, `Ska Fusion`)
  - **Funk & R&B**, **Jazz & Blues**, **Latin**, **Odd Time** (`5/4`, `7/8`, `6/8`)
- **SoundFont de estudio integrado (GeneralUser GS)** + **cargador de `.sf2` personalizado**:
  - 10 kits de estudio reales (`Standard Studio`, `Live Room Rock`, `Power Rock & Metal`, `Jazz Acoustic`, `Jazz Brush`, `Orchestral`, `TR-808 / 909`, `Club Dance`, `Electronic`, `Standard 2 / Latin`) + `Lo-Fi Warm`.
  - 8 presets reales de bajo de estudio (`32. Acoustic Bass` hasta `39. Synth Bass 2`) con liberación expresiva al mantener (hold-to-sustain), velocidad táctil y ataque sincronizado al pulso en el teclado integrado.
- **Plugin VST3 nativo incluido (`CowDrums.vst3`, Windows y Linux)**:
  - Construido con **JUCE 8 + TinySoundFont** en [vst3/](vst3/), incrustando los **95 presets** y el SoundFont **GeneralUser GS** directamente en el binario del plugin.
  - Soporta **sincronización con DAW** (tempo + cursor de reproducción), **entrada MIDI en vivo** (percusión GM), **Main A / Var B / Fill / Auto-Fill 4B**, carga de `.sf2` personalizados y guardado/restauración completa del estado del proyecto en el DAW.
  - Incluido dentro de los instaladores `.msi` (Windows) y `.deb` (Linux): abre CowDrums Desktop y haz clic en **`⋮ → Install VST3 Plugin to DAW`** para instalar `CowDrums.vst3` en `~/.vst3` (Linux) o `%LOCALAPPDATA%\Programs\Common\VST3` (Windows) con un solo clic.
- **MIDI y Bluetooth LE**:
  - Soporte MIDI de escritorio y WinRT BLE MIDI en Windows con diálogo BLE compacto, botones de transporte mapeados automáticamente y perfiles para M-VAVE **SMC-PAD**, **SMK-37 Pro** y **SMK-25 Mini**.
- **Vista Perform configurable y audio adaptativo**:
  - Diseños configurables de cuadrícula de pads y ventana simplificada de ajustes de pad (selector desplegable de sonidos por categoría de todos los kits y deslizador de velocidad).
  - Detección automática de baja memoria RAM y degradación adaptativa de audio.
- **Atajos de teclado de escritorio**:
  - `Space` — Reproducir / Detener
  - `F` — Disparar Drum Fill
  - `1`–`9` — Disparar pads de batería
- **Exportación WAV y MIDI estándar**: Renderiza offline cualquier patrón a `.wav` estéreo de 44.1 kHz o `.mid` en Canal GM 10.
- **Persistencia multiplataforma e idioma**: Los presets personalizados, canciones y SoundFonts `.sf2` importados se guardan en `~/.cowdrums/` tanto en Windows como en Linux. Incluye interfaz en inglés/español y actualizador automático integrado.

## Tecnologías

- **App de escritorio**: Kotlin 2.0.21, Compose Multiplatform Desktop 1.7.0, Gradle 8.8, JDK 21
- **Plugin VST3**: C++17, JUCE 8, TinySoundFont, CMake 3.22+

## Ejecutar o compilar localmente

Requiere **JDK 21**, **Gradle 8.8+** y **CMake 3.22+ / C++17** (para VST3):

```bash
# 1. Compilar el plugin VST3 nativo (Linux o Windows)
cmake -B vst3/build -S vst3 -DCMAKE_BUILD_TYPE=Release
cmake --build vst3/build --target CowDrumsVST3_VST3 --config Release

# 2. Ejecutar la app de escritorio
gradle run

# 3. Ejecutar pruebas unitarias
gradle test

# 4. Compilar el instalador nativo (.deb en Linux, .msi en Windows) con CowDrums.vst3 incluido
gradle packageDistributionForCurrentOS
```

Los instaladores precompilados y los paquetes VST3 independientes se generan automáticamente en cada push a `main` mediante [GitHub Actions](https://github.com/OmgItsThecow/CowDrums-Desktop/actions).

---

Parte de la [Cow Music Suite](https://omgitsthecow.github.io).
