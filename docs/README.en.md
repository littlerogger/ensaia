<p align="center"><img src="icone.png" width="96" alt="Ensaia icon"></p>

<h1 align="center">Ensaia</h1>
<p align="center"><b>Split any song into stems and practice along.</b></p>
<p align="center">
<a href="../README.md">Português</a> ·
<b>English</b> ·
<a href="README.es.md">Español</a> ·
<a href="README.fr.md">Français</a> ·
<a href="README.de.md">Deutsch</a> ·
<a href="README.it.md">Italiano</a> ·
<a href="README.ja.md">日本語</a> ·
<a href="README.zh-CN.md">中文</a>
</p>

---

**Ensaia** ("practice" in Brazilian Portuguese) is an app for musicians, for Android and Windows. It takes any song and splits each instrument into its own track: vocals, drums, bass, guitar, keys. Mute your instrument and play over the rest, as if you were with the band.

Everything runs on your own devices. No subscription, no account, and your music is never uploaded to third-party servers.

<p align="center"><a href="https://github.com/littlerogger/ensaia/releases/latest"><b>⬇️ Download for Windows and Android</b></a></p>

> **Test version.** Ensaia is being tested by a small group of musicians. If something goes wrong, [tell us here](https://github.com/littlerogger/ensaia/issues/new/choose). The app is in Portuguese, English and Spanish.

<p align="center"><img src="pc-player.jpg" alt="Ensaia player on Windows with 6 separated stems"></p>

## Highlights

- 🎚️ **7 stems on the PC:** lead vocals, backing vocals, drums, bass, guitar, piano/keys and other. 4 stems on the phone, without a PC.
- 🎸 **A mode for your instrument:** singer, drummer, bassist, guitarist or keyboardist. Every song opens without your part.
- 🥁 **Smart metronome:** detects the BPM and the beats of the song itself and clicks along, with a 4 or 8 beat count-in.
- 🐢 **Independent tempo and pitch:** slow a solo down without changing the key, or change the key without changing the speed.
- 🔁 **Loop sections** to drill the same part as many times as you need.
- 📋 **Setlists and stage mode:** build your gig repertoire and play it in order, with a full-screen view made for live use.
- 💾 **Every song remembers how you left it:** volumes, mutes, metronome, pitch, speed and loop.
- 🔎 **YouTube Music search**, including full albums (an album becomes a setlist).
- 🔄 **PC and phone in sync** over your home Wi-Fi.
- 📤 **Export** to WAV, FLAC or MP3, or drag a stem straight into your DAW.

## Windows app

The PC app looks like a studio: one lane per instrument with a colored waveform, and a bar ruler built from the detected beats.

**DAW-style player**
- Each track has volume, **M** (mute), **S** (solo), **pan** and a level meter.
- Click the waveform or the ruler to jump there. Drag on the ruler to set a loop.
- The bottom bar has play, previous and next song, loop, metronome, pitch, speed and master volume.
- Pick the audio output in Settings, with a **Test** button that plays a beep on it.

**Library, search and queue**

<p align="center"><img src="pc-biblioteca.jpg" alt="Ensaia library on Windows"></p>

- **Library** as a list with BPM, number of stems, duration and a filter.
- **Search** Songs, Albums or Videos. One click downloads and separates the song.
- **Add a file** from your computer: MP3, M4A, WAV, FLAC, OGG, MP4 and more.
- **Queue** with the progress of each separation. Songs are separated one at a time, on the graphics card (NVIDIA, or AMD/Intel on Turbo quality) or on the processor.

**Export**

<p align="center"><img src="pc-exportar.jpg" width="420" alt="Export dialog"></p>

- **Separate stems** (one file per stem, you pick which) or **Current mix** (one file with what you are hearing).
- **WAV** and **FLAC** at 24-bit, **MP3** at 320 kbps. If you changed pitch or speed, you can apply it to the file.
- Drag a track's **⋮⋮** handle to drop the stem straight into Reaper, FL Studio, Ableton or a folder.

**Stage mode**

<p align="center"><img src="pc-palco.jpg" alt="Full-screen stage mode"></p>

A full-screen view for playing live, with:
- the song title in big letters;
- the BPM (adjusted for the speed) and the time left;
- a light that flashes on every beat, brighter on the first beat of each bar, plus the count-in numbers;
- the whole setlist on the side, with the current song highlighted.

The arrow keys change songs and Esc leaves.

**Always at hand:** Ensaia starts with Windows, minimized to an icon next to the clock. Closing the window only hides it: the app keeps separating songs and serving the phone. To quit for real, use **Sair** (Quit) on the icon.

**Keyboard shortcuts**

| Key | Action |
|---|---|
| Space | Play / pause |
| ← / → | Back / forward 5 seconds |
| Home | Back to the start |
| 1 to 7 | Mute that track |
| M | Metronome on / off |
| L | Loop 4 bars / clear the loop |
| ↑ / ↓ | Master volume |
| PgUp / PgDn | Previous / next song in the setlist |
| P | Stage mode (Esc leaves) |
| Ctrl+E | Export |

## Android app

<p align="center">
  <img src="celular-player.png" width="250" alt="Ensaia player on the phone">
  <img src="celular-palco.png" width="250" alt="Stage mode on the phone">
  <img src="celular-biblioteca.png" width="250" alt="Library on the phone">
</p>

- Mixing desk with faders, level meters, **M** and **S** per track. With more than 4 stems the desk scrolls sideways.
- Smart metronome, count-in, speed, pitch, loop and WAV export.
- Library, setlists with drag-to-reorder, queue and YouTube Music search.
- **Separates on the phone itself**, even with no PC around. It takes a few minutes per song, into 4 stems.
- In Portuguese, English and Spanish, following the phone's language (you can change it in Settings).

## How the PC and the phone talk

With both on the same Wi-Fi and Ensaia open on the PC:

1. The phone finds the PC by itself. The first time, tap **"Connect to PC"** at the top of the library: the PC shows a window with a 4-digit code, the same one the phone shows, and you choose **Allow** or **Refuse**. Only allowed phones can sync, and you can remove any of them in Settings.
2. PC songs show up on the phone as **"On the computer · tap to download"**. Download only the ones you want. In a setlist, one button downloads them all, handy before a gig.
3. **Setlists** and **per-song settings** stay the same on both. If you change them on both devices, the most recent change wins.
4. In **Computer** mode (phone Settings), songs you add on the phone go to the PC queue, which separates them into 7 stems and sends them back.

## How separation works

| Where | Models | Stems |
|---|---|---|
| PC (NVIDIA GPU) | BS-Roformer separates the vocals → Mel-Roformer splits lead and backing vocals → HT-Demucs 6 separates the instruments | 7, as 16-bit FLAC |
| Phone | HT-Demucs in ONNX, on the phone's processor | 4 |

On an RTX 3060, a 3 to 5 minute song takes 1 to 2 minutes. BPM and beats are detected from the stems themselves, mainly drums and bass.

The **Turbo** quality takes about 12 seconds for a 4-minute song, with 6 stems and a little more sound leaking between them. Without an NVIDIA card it is the default: Ensaia tries the PC's graphics card (AMD, Intel or other, through DirectX 12) and uses it if it is faster; otherwise it uses the processor, in about 3 minutes (measured on a Ryzen 5 5600X). AMD and Intel support is new and has not been tested on one of those cards yet.

## Install

Get the latest version on the [Releases](https://github.com/littlerogger/ensaia/releases/latest) page.

**Windows**

Needs 64-bit Windows 10 or 11 and about 6 GB of free space. An NVIDIA graphics card is recommended but not required: without one, Turbo quality takes about 3 minutes per song on a Ryzen 5 5600X.

1. Download `Ensaia-Setup-x.y.z.exe` and open it.
2. Windows will probably show the blue **"Windows protected your PC"** warning, because the installer has no paid digital signature. Click **More info** and then **Run anyway**.
3. Ensaia installs for your user only, without asking for administrator rights. To uninstall, use Windows Settings > Apps.
4. On the first separation, the app downloads the engine (Python and libraries, about 3 GB) and the models (1.6 GB). The progress shows in the queue.

**Android**

Needs Android 8 or newer with a 64-bit processor.

1. On the phone, download `Ensaia-Android-x.y.z.apk` and open the file.
2. If Android asks, allow your browser or file manager to **install unknown apps**.
3. To update, install the new version over the old one. Your songs stay on the phone.

**Updates:** when it opens, the app checks GitHub for a new version and shows a notice with the download link.

## Build

Requirements: JDK 21, Android SDK (API 36), [uv](https://github.com/astral-sh/uv) and [Inno Setup 6](https://jrsoftware.org/isinfo.php) for the Windows installer, and Python 3.14 with an NVIDIA GPU to work on the PC engine.

| Folder | What it is |
|---|---|
| `android/` | Android app (Kotlin, Jetpack Compose, ONNX Runtime) |
| `desktop/` | Windows app (Kotlin, Compose for Desktop) and the sync server |
| `engine/` | Separation engine and export converter (Python, PyTorch, audio-separator) |
| `cloud/` | Paused experiment for separating in the cloud |

**Android**
1. Download the HT-Demucs ONNX model (`htdemucs_fp16weights.onnx`, MIT license) and save it as `android/app/src/main/assets/htdemucs.onnx`.
2. `cd android && ./gradlew assembleDebug`

**PC engine:** the installed app downloads the engine by itself. For development, create the environment with the commands at the top of [`engine/requirements.txt`](../engine/requirements.txt) in `.tools/pyenv-sep`; the app run from inside the project uses it and the models in `.tools/sep-models`.

**Windows app**
1. Put `uv.exe` in `.tools/uv/` and Inno Setup in `.tools/innosetup/` (the JDK goes in `.tools/jdk-21.0.13+9`).
2. Run `desktop/Gerar instalador.ps1 -Version x.y.z`. It builds the app and the installer in `desktop/build/installer/`; with `-Install` it also installs it on this PC.
3. After changing the app's texts, run `python desktop/check-strings.py` to check that everything is translated.

## Found a problem?

Ensaia is still being tested, so every report helps.

1. In the app, open **Settings > About and support** and tap **Copy support info**. It copies the version, the device and the app's latest errors, with no songs or personal data.
2. Tap **Report a problem** (or open the [Issues](https://github.com/littlerogger/ensaia/issues/new/choose)), describe what happened and paste the info. You need a free GitHub account; if you don't have one, send the report to whoever shared the app with you.

On the PC, the error log is at `%USERPROFILE%\Ensaia\ensaia.log`.

## FAQ

**Do I need a graphics card?** No. With an NVIDIA card the PC separates a song in 1 to 2 minutes, or about 12 seconds on Turbo; without one, Turbo takes about 3 minutes on the processor. The phone separates by itself, more slowly and into 4 stems.

**Does it work with an audio interface?** Yes. Pick the output in Settings. Ensaia uses the regular Windows audio (not ASIO).

**Can it split rhythm and lead guitar?** Not yet. There is no reliable open model for that, so guitar comes out as one stem.

**Does my music go to any server?** No. Separation happens on your PC or phone, and sync goes straight between the two over your network.

## Notes

- Ensaia is a **music practice** tool. Respect the rights of the songs and the terms of the services they come from.
- The sync server only works on your local network and **only serves phones you have allowed**. Files sent from the phone are limited to 300 MB.
- When it opens, the app asks GitHub whether there is a new version. None of your data is sent.

## License

[GPL-3.0](../LICENSE). Ensaia uses, among others, [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPL-3.0), [audio-separator](https://github.com/nomadkaraoke/python-audio-separator) (MIT), [Demucs](https://github.com/facebookresearch/demucs) (MIT), [ONNX Runtime](https://github.com/microsoft/onnxruntime) (MIT), [PyTorch](https://github.com/pytorch/pytorch) (BSD) and [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) (Apache-2.0), [IBM Plex Sans](https://github.com/IBM/plex) (OFL-1.1).
