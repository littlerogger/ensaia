<p align="center"><img src="icone.png" width="96" alt="Ensaia-Symbol"></p>

<h1 align="center">Ensaia</h1>
<p align="center"><b>Zerlege jeden Song in Spuren und übe dazu.</b></p>
<p align="center">
<a href="../README.md">Português</a> ·
<a href="README.en.md">English</a> ·
<a href="README.es.md">Español</a> ·
<a href="README.fr.md">Français</a> ·
<b>Deutsch</b> ·
<a href="README.it.md">Italiano</a> ·
<a href="README.ja.md">日本語</a> ·
<a href="README.zh-CN.md">中文</a>
</p>

---

**Ensaia** („probe“ auf brasilianischem Portugiesisch) ist eine App für Musikerinnen und Musiker, für Android und Windows. Sie nimmt jeden Song und legt jedes Instrument auf eine eigene Spur: Gesang, Schlagzeug, Bass, Gitarre, Keyboard. Schalte dein Instrument stumm und spiel zum Rest, als wärst du mit der Band im Proberaum.

Alles läuft auf deinen eigenen Geräten. Kein Abo, kein Konto, und deine Musik wird nie auf fremde Server hochgeladen.

<p align="center"><a href="https://github.com/littlerogger/ensaia/releases/latest"><b>⬇️ Für Windows und Android herunterladen</b></a></p>

> **Testversion.** Ensaia wird gerade von einer kleinen Gruppe von Musikerinnen und Musikern getestet. Wenn etwas nicht klappt, [sag es uns hier](https://github.com/littlerogger/ensaia/issues/new/choose). Die App ist auf Portugiesisch, Englisch und Spanisch.

<p align="center"><img src="pc-player.jpg" alt="Ensaia-Player unter Windows mit 6 getrennten Spuren"></p>

## Highlights

- 🎚️ **7 Spuren am PC:** Leadgesang, Backgroundgesang, Schlagzeug, Bass, Gitarre, Piano/Keys und Sonstiges. Auf dem Handy ohne PC sind es 4.
- 🎸 **Modus für dein Instrument:** Gesang, Schlagzeug, Bass, Gitarre oder Keyboard. Jeder Song öffnet sich ohne deinen Part.
- 🥁 **Intelligentes Metronom:** erkennt BPM und Schläge des Songs selbst und klickt mit, mit 4 oder 8 Schlägen Einzähler.
- 🐢 **Tempo und Tonhöhe unabhängig:** ein Solo verlangsamen, ohne die Tonart zu ändern, oder die Tonart ändern, ohne das Tempo zu ändern.
- 🔁 **Loops** für Passagen, die du so oft wiederholen kannst, wie du willst.
- 📋 **Setlists und Bühnenmodus:** stell das Konzertprogramm zusammen und spiel es der Reihe nach, mit einer Vollbildansicht für die Bühne.
- 💾 **Jeder Song merkt sich deine Einstellungen:** Lautstärken, Mutes, Metronom, Tonhöhe, Tempo und Loop.
- 🔎 **Suche in YouTube Music**, auch ganze Alben (ein Album wird zur Setlist).
- 🔄 **PC und Handy synchron** über das WLAN zu Hause.
- 📤 **Export** als WAV, FLAC oder MP3, oder zieh eine Spur direkt in deine DAW.

## Windows-App

Die PC-App sieht aus wie ein Studio: eine Spur pro Instrument mit farbiger Wellenform und ein Takt-Lineal, das aus den erkannten Schlägen entsteht.

**Player im DAW-Stil**
- Jede Spur hat Lautstärke, **M** (Mute), **S** (Solo), **Panorama** und Pegelanzeige.
- Klick auf die Wellenform oder das Lineal springt an diese Stelle. Ziehen auf dem Lineal setzt einen Loop.
- Die untere Leiste hat Play, vorheriger und nächster Song, Loop, Metronom, Tonhöhe, Tempo und Gesamtlautstärke.
- Den Audioausgang wählst du in den Einstellungen, mit einem **Testen**-Knopf, der dort einen Piepton abspielt.

**Bibliothek, Suche und Warteschlange**

<p align="center"><img src="pc-biblioteca.jpg" alt="Ensaia-Bibliothek unter Windows"></p>

- **Bibliothek** als Liste mit BPM, Anzahl der Spuren, Dauer und Filter.
- **Suche** nach Songs, Alben oder Videos. Ein Klick lädt den Song herunter und trennt ihn.
- **Datei hinzufügen** vom Computer: MP3, M4A, WAV, FLAC, OGG, MP4 und mehr.
- **Warteschlange** mit dem Fortschritt jeder Trennung. Die Songs werden nacheinander auf der Grafikkarte (NVIDIA, oder AMD/Intel in der Qualität Turbo) oder auf dem Prozessor getrennt.

**Export**

<p align="center"><img src="pc-exportar.jpg" width="420" alt="Export-Dialog"></p>

- **Einzelne Spuren** (eine Datei pro Spur, du wählst welche) oder **Aktueller Mix** (eine Datei mit dem, was du gerade hörst).
- **WAV** und **FLAC** mit 24 Bit, **MP3** mit 320 kbit/s. Wenn du Tonhöhe oder Tempo geändert hast, kannst du das auf die Datei anwenden.
- Zieh den Griff **⋮⋮** einer Spur, um sie direkt in Reaper, FL Studio, Ableton oder einen Ordner abzulegen.

**Bühnenmodus**

<p align="center"><img src="pc-palco.jpg" alt="Bühnenmodus im Vollbild"></p>

Vollbild für den Live-Einsatz, mit:
- dem Songtitel in großer Schrift;
- dem BPM (an das Tempo angepasst) und der Restzeit;
- einem Licht, das auf jedem Schlag blinkt, stärker auf der Eins jedes Takts, dazu die Zahlen des Einzählers;
- der ganzen Setlist an der Seite, mit dem aktuellen Song hervorgehoben.

Die Pfeiltasten wechseln den Song, Esc beendet den Modus.

**Immer griffbereit:** Ensaia startet mit Windows, minimiert als Symbol neben der Uhr. Das Fenster zu schließen versteckt es nur: Die App trennt weiter Songs und versorgt das Handy. Zum wirklichen Beenden **Sair** (Beenden) am Symbol wählen.

**Tastenkürzel**

| Taste | Funktion |
|---|---|
| Leertaste | Abspielen / Pause |
| ← / → | 5 Sekunden zurück / vor |
| Pos1 | Zum Anfang |
| 1 bis 7 | Diese Spur stummschalten |
| M | Metronom an / aus |
| L | 4 Takte loopen / Loop entfernen |
| ↑ / ↓ | Gesamtlautstärke |
| Bild↑ / Bild↓ | Vorheriger / nächster Song der Setlist |
| P | Bühnenmodus (Esc beendet) |
| Strg+E | Exportieren |

## Android-App

<p align="center">
  <img src="celular-player.png" width="250" alt="Ensaia-Player auf dem Handy">
  <img src="celular-palco.png" width="250" alt="Bühnenmodus auf dem Handy">
  <img src="celular-biblioteca.png" width="250" alt="Bibliothek auf dem Handy">
</p>

- Mischpult mit Fadern, Pegelanzeigen, **M** und **S** pro Spur. Bei mehr als 4 Spuren lässt sich das Pult seitlich scrollen.
- Intelligentes Metronom, Einzähler, Tempo, Tonhöhe, Loop und WAV-Export.
- Bibliothek, Setlists mit Umsortieren per Ziehen, Warteschlange und Suche in YouTube Music.
- **Trennt direkt auf dem Handy**, auch ohne PC in der Nähe. Das dauert einige Minuten pro Song, in 4 Spuren.
- Auf Portugiesisch, Englisch und Spanisch, passend zur Sprache des Handys (änderbar in den Einstellungen).

## Wie PC und Handy zusammenarbeiten

Wenn beide im selben WLAN sind und Ensaia auf dem PC läuft:

1. Das Handy findet den PC von selbst. Beim ersten Mal tippst du oben in der Bibliothek auf **„Mit dem PC verbinden“**: Der PC zeigt ein Fenster mit einem 4-stelligen Code, demselben wie auf dem Handy, und du wählst **Erlauben** oder **Ablehnen**. Nur erlaubte Handys synchronisieren, und du kannst jedes in den Einstellungen wieder entfernen.
2. Die Songs des PCs erscheinen auf dem Handy mit **„Auf dem Computer · zum Herunterladen tippen“**. Lade nur die herunter, die du willst. In einer Setlist lädt ein Knopf alle auf einmal, praktisch vor einem Auftritt.
3. **Setlists** und die **Einstellungen jedes Songs** bleiben auf beiden gleich. Änderst du auf beiden Geräten etwas, gilt die neueste Änderung.
4. Im Modus **Computer** (Einstellungen am Handy) landen Songs, die du am Handy hinzufügst, in der Warteschlange des PCs, der sie in 7 Spuren trennt und zurückschickt.

## So funktioniert die Trennung

| Wo | Modelle | Spuren |
|---|---|---|
| PC (NVIDIA-Grafikkarte) | BS-Roformer trennt den Gesang → Mel-Roformer teilt Lead- und Backgroundgesang → HT-Demucs 6 trennt die Instrumente | 7, als 16-Bit-FLAC |
| Handy | HT-Demucs in ONNX, auf dem Prozessor des Handys | 4 |

Auf einer RTX 3060 braucht ein Song von 3 bis 5 Minuten 1 bis 2 Minuten. BPM und Schläge werden aus den Spuren selbst erkannt, vor allem aus Schlagzeug und Bass.

Die Qualität **Turbo** braucht für einen 4-Minuten-Song etwa 12 Sekunden, mit 6 Spuren und etwas mehr Übersprechen zwischen ihnen. Ohne NVIDIA-Karte ist sie voreingestellt: Ensaia probiert die Grafikkarte des PCs (AMD, Intel oder andere, über DirectX 12) und nutzt sie, wenn sie schneller ist; sonst den Prozessor, in etwa 3 Minuten (gemessen auf einem Ryzen 5 5600X). Die Unterstützung für AMD und Intel ist neu und wurde auf einer solchen Karte noch nicht getestet.

## Installieren

Die neueste Version gibt es auf der Seite [Releases](https://github.com/littlerogger/ensaia/releases/latest).

**Windows**

Nötig sind Windows 10 oder 11 (64 Bit) und etwa 6 GB freier Speicher. Eine NVIDIA-Grafikkarte wird empfohlen, ist aber kein Muss: ohne sie braucht die Qualität Turbo auf einem Ryzen 5 5600X etwa 3 Minuten pro Song.

1. Lade `Ensaia-Setup-x.y.z.exe` herunter und öffne die Datei.
2. Windows zeigt vermutlich die blaue Warnung **„Der Computer wurde durch Windows geschützt“**, weil das Installationsprogramm keine kostenpflichtige digitale Signatur hat. Klicke auf **Weitere Informationen** und dann auf **Trotzdem ausführen**.
3. Ensaia wird nur für deinen Benutzer installiert, ohne Administratorrechte. Deinstallieren geht über Windows-Einstellungen > Apps.
4. Bei der ersten Trennung lädt die App die Engine (Python und Bibliotheken, etwa 3 GB) und die Modelle (1,6 GB) herunter. Der Fortschritt erscheint in der Warteschlange.

**Android**

Nötig ist Android 8 oder neuer mit 64-Bit-Prozessor.

1. Lade auf dem Handy `Ensaia-Android-x.y.z.apk` herunter und öffne die Datei.
2. Wenn Android fragt, erlaube dem Browser oder Dateimanager, **unbekannte Apps zu installieren**.
3. Zum Aktualisieren installierst du die neue Version einfach darüber. Deine Songs bleiben auf dem Handy.

**Updates:** Beim Öffnen fragt die App bei GitHub nach einer neuen Version und zeigt einen Hinweis mit dem Download-Link.

## Bauen

Voraussetzungen: JDK 21, Android SDK (API 36), [uv](https://github.com/astral-sh/uv) und [Inno Setup 6](https://jrsoftware.org/isinfo.php) für den Windows-Installer sowie Python 3.14 mit einer NVIDIA-Grafikkarte, um an der PC-Engine zu arbeiten.

| Ordner | Inhalt |
|---|---|
| `android/` | Android-App (Kotlin, Jetpack Compose, ONNX Runtime) |
| `desktop/` | Windows-App (Kotlin, Compose for Desktop) und der Sync-Server |
| `engine/` | Trenn-Engine und Export-Konverter (Python, PyTorch, audio-separator) |
| `cloud/` | Pausiertes Experiment zur Trennung in der Cloud |

**Android**
1. Lade das HT-Demucs-ONNX-Modell (`htdemucs_fp16weights.onnx`, MIT-Lizenz) herunter und speichere es als `android/app/src/main/assets/htdemucs.onnx`.
2. `cd android && ./gradlew assembleDebug`

**PC-Engine:** Die installierte App lädt die Engine selbst herunter. Zum Entwickeln erstelle die Umgebung mit den Befehlen oben in [`engine/requirements.txt`](../engine/requirements.txt) in `.tools/pyenv-sep`; die aus dem Projekt gestartete App nutzt sie und die Modelle in `.tools/sep-models`.

**Windows-App**
1. Lege `uv.exe` in `.tools/uv/` und Inno Setup in `.tools/innosetup/` ab (das JDK liegt in `.tools/jdk-21.0.13+9`).
2. Führe `desktop/Gerar instalador.ps1 -Version x.y.z` aus. Es baut die App und den Installer in `desktop/build/installer/`; mit `-Install` wird er auch auf diesem PC installiert.
3. Nach Änderungen an Texten der App führe `python desktop/check-strings.py` aus, um zu prüfen, ob alles übersetzt ist.

## Ein Problem gefunden?

Ensaia ist noch in der Testphase, jede Meldung hilft.

1. Öffne in der App **Settings > About and support** und tippe auf **Copy support info**. Das kopiert Version, Gerät und die letzten Fehler der App, ohne Songs oder persönliche Daten.
2. Tippe auf **Report a problem** (oder öffne die [Issues](https://github.com/littlerogger/ensaia/issues/new/choose)), beschreib, was passiert ist, und füge die Infos ein. Du brauchst ein kostenloses GitHub-Konto; ohne Konto schick die Meldung an die Person, von der du die App hast.

Am PC liegt das Fehlerprotokoll unter `%USERPROFILE%\Ensaia\ensaia.log`.

> Die App gibt es nicht auf Deutsch: Die Menünamen oben stammen aus der englischen Version.

## Häufige Fragen

**Brauche ich eine Grafikkarte?** Nein. Mit einer NVIDIA-Karte trennt der PC einen Song in 1 bis 2 Minuten, mit Turbo in etwa 12 Sekunden; ohne sie braucht Turbo auf dem Prozessor etwa 3 Minuten. Das Handy trennt selbst, langsamer und in 4 Spuren.

**Funktioniert es mit einem Audio-Interface?** Ja. Wähle den Ausgang in den Einstellungen. Ensaia nutzt das normale Windows-Audio (nicht ASIO).

**Kann es Rhythmus- und Leadgitarre trennen?** Noch nicht. Dafür gibt es kein verlässliches offenes Modell, die Gitarre kommt daher als eine Spur.

**Geht meine Musik an einen Server?** Nein. Die Trennung passiert auf deinem PC oder Handy, und die Synchronisierung läuft direkt zwischen beiden über dein Netzwerk.

## Hinweise

- Ensaia ist ein Werkzeug zum **Üben**. Achte die Rechte an den Songs und die Bedingungen der Dienste, aus denen sie stammen.
- Der Sync-Server läuft nur im lokalen Netzwerk und **antwortet nur Handys, die du erlaubt hast**. Vom Handy gesendete Dateien sind auf 300 MB begrenzt.
- Beim Öffnen fragt die App bei GitHub, ob es eine neue Version gibt. Dabei werden keine Daten von dir gesendet.

## Lizenz

[GPL-3.0](../LICENSE). Ensaia nutzt unter anderem [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPL-3.0), [audio-separator](https://github.com/nomadkaraoke/python-audio-separator) (MIT), [Demucs](https://github.com/facebookresearch/demucs) (MIT), [ONNX Runtime](https://github.com/microsoft/onnxruntime) (MIT), [PyTorch](https://github.com/pytorch/pytorch) (BSD) und [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) (Apache-2.0), [IBM Plex Sans](https://github.com/IBM/plex) (OFL-1.1).
