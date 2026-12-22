<p align="center"><img src="icone.png" width="96" alt="Ensaia 图标"></p>

<h1 align="center">Ensaia</h1>
<p align="center"><b>把任何歌曲分离成多条音轨，跟着一起练。</b></p>
<p align="center">
<a href="../README.md">Português</a> ·
<a href="README.en.md">English</a> ·
<a href="README.es.md">Español</a> ·
<a href="README.fr.md">Français</a> ·
<a href="README.de.md">Deutsch</a> ·
<a href="README.it.md">Italiano</a> ·
<a href="README.ja.md">日本語</a> ·
<b>中文</b>
</p>

---

**Ensaia**（巴西葡萄牙语，意为“排练吧”）是一款面向音乐人的应用，支持 Android 和 Windows。它能把任何歌曲里的每件乐器分到单独的音轨：人声、鼓、贝斯、吉他、键盘。把你自己的乐器静音，跟着其余部分演奏，就像和乐队一起排练。

所有处理都在你自己的设备上完成。无需订阅，无需账号，你的音乐也不会上传到任何第三方服务器。

<p align="center"><a href="https://github.com/littlerogger/ensaia/releases/latest"><b>⬇️ 下载 Windows 版和 Android 版</b></a></p>

> **测试版。** Ensaia 目前正由一小群音乐人测试。遇到问题请[在这里告诉我们](https://github.com/littlerogger/ensaia/issues/new/choose)。应用界面支持葡萄牙语、英语和西班牙语。

<p align="center"><img src="pc-player.jpg" alt="Windows 版 Ensaia 播放器，显示 6 条分离音轨"></p>

## 亮点

- 🎚️ **电脑上分离 7 条音轨：** 主唱、和声、鼓、贝斯、吉他、钢琴/键盘和其他。没有电脑时，手机可分离 4 条。
- 🎸 **乐器模式：** 主唱、鼓手、贝斯手、吉他手或键盘手。每首歌打开时都会去掉你的声部。
- 🥁 **智能节拍器：** 识别歌曲本身的 BPM 和节拍并跟着打点，开始前可预备 4 拍或 8 拍。
- 🐢 **速度和音调互不影响：** 放慢一段独奏而不改变音调，或者改变音调而不改变速度。
- 🔁 **段落循环**，同一段想练多少遍就练多少遍。
- 📋 **歌单和舞台模式：** 排好演出曲目并按顺序演奏，还有专为现场设计的全屏界面。
- 💾 **每首歌都记得你的设置：** 音量、静音、节拍器、音调、速度和循环。
- 🔎 **搜索 YouTube Music**，也能导入整张专辑（专辑会变成一个歌单）。
- 🔄 **电脑和手机** 通过家里的 Wi-Fi **同步**。
- 📤 **导出** 为 WAV、FLAC 或 MP3，或者把音轨直接拖进你的宿主软件（DAW）。

## Windows 应用

电脑版看起来像录音棚：每件乐器一条带彩色波形的音轨，上方是根据识别出的节拍生成的小节标尺。

**DAW 风格的播放器**
- 每条音轨都有音量、**M**（静音）、**S**（独奏）、**声像** 和电平表。
- 点击波形或标尺即可跳到该位置；在标尺上拖动可设置循环。
- 底部栏有播放、上一首/下一首、循环、节拍器、音调、速度和总音量。
- 在设置中选择音频输出，**测试** 按钮会在该输出上播放提示音。

**曲库、搜索和队列**

<p align="center"><img src="pc-biblioteca.jpg" alt="Windows 版 Ensaia 的曲库"></p>

- 列表形式的 **曲库**，显示 BPM、音轨数、时长，并可筛选。
- **搜索** 歌曲、专辑或视频，点一下就会下载并分离。
- 从电脑 **添加文件**：MP3、M4A、WAV、FLAC、OGG、MP4 等。
- **队列** 显示每次分离的进度。歌曲在显卡（NVIDIA，或在 Turbo 音质下使用 AMD/Intel）或处理器上逐首分离。

**导出**

<p align="center"><img src="pc-exportar.jpg" width="420" alt="导出窗口"></p>

- **分轨导出**（每条音轨一个文件，可自选导出哪些）或 **当前混音**（把你正在听的效果导出为一个文件）。
- **WAV** 和 **FLAC** 为 24 位，**MP3** 为 320 kbps。如果改过音调或速度，可以把改动应用到文件里。
- 拖动音轨左侧的 **⋮⋮** 把手，可以把它直接放进 Reaper、FL Studio、Ableton 或文件夹。

**舞台模式**

<p align="center"><img src="pc-palco.jpg" alt="全屏舞台模式"></p>

用于现场演出的全屏界面，显示：
- 大字的歌名；
- BPM（已按速度调整）和剩余时间；
- 随节拍闪烁的灯（每小节第一拍更亮），以及预备拍的数字；
- 侧边显示整个歌单，并突出当前歌曲。

方向键切换歌曲，Esc 退出。

**随时待命：** Ensaia 随 Windows 启动，以图标形式待在时钟旁。关闭窗口只是把它隐藏，应用会继续分离歌曲并为手机提供同步。要彻底退出，请在图标上选择 **Sair**（退出）。

**键盘快捷键**

| 按键 | 功能 |
|---|---|
| 空格 | 播放 / 暂停 |
| ← / → | 后退 / 前进 5 秒 |
| Home | 回到开头 |
| 1 到 7 | 静音对应音轨 |
| M | 开 / 关节拍器 |
| L | 循环 4 小节 / 取消循环 |
| ↑ / ↓ | 总音量 |
| PgUp / PgDn | 歌单中的上一首 / 下一首 |
| P | 舞台模式（Esc 退出） |
| Ctrl+E | 导出 |

## Android 应用

<p align="center">
  <img src="celular-player.png" width="250" alt="手机版 Ensaia 播放器">
  <img src="celular-palco.png" width="250" alt="手机舞台模式">
  <img src="celular-biblioteca.png" width="250" alt="手机曲库">
</p>

- 调音台，带推子、电平表，以及每条音轨的 **M** 和 **S**。超过 4 条音轨时，调音台可以左右滑动。
- 智能节拍器、预备拍、速度、音调、循环和 WAV 导出。
- 曲库、可拖动排序的歌单、队列和 YouTube Music 搜索。
- 即使附近没有电脑，也能 **直接在手机上分离**，每首需要几分钟，分为 4 条音轨。
- 界面支持葡萄牙语、英语和西班牙语，跟随手机语言(可在设置中更改)。

## 电脑和手机如何协作

两台设备连在同一个 Wi-Fi 上，并且电脑上开着 Ensaia 时：

1. 手机会自动找到电脑。第一次使用时，点曲库顶部的 **“连接到电脑”**：电脑会弹出一个窗口，显示和手机上相同的 4 位数字码，你可以选择 **允许** 或 **拒绝**。只有被允许的手机才能同步，也可以随时在设置中移除。
2. 电脑上的歌曲会出现在手机上，标着 **“在电脑上 · 点按下载”**。只下载你想要的。在歌单里，一个按钮就能全部下载，演出前很方便。
3. **歌单** 和 **每首歌的设置** 在两边保持一致。如果在两台设备上都做了修改，以最新的修改为准。
4. 在 **电脑** 模式下（手机设置中），在手机上添加的歌曲会进入电脑的队列，由电脑分离成 7 条音轨后再传回手机。

## 分离原理

| 位置 | 模型 | 音轨数 |
|---|---|---|
| 电脑（NVIDIA 显卡） | BS-Roformer 分离人声 → Mel-Roformer 拆分主唱与和声 → HT-Demucs 6 分离乐器 | 7 条，16 位 FLAC |
| 手机 | ONNX 版 HT-Demucs，在手机处理器上运行 | 4 条 |

在 RTX 3060 上，一首 3 到 5 分钟的歌需要 1 到 2 分钟。BPM 和节拍主要根据鼓和贝斯音轨识别。

**Turbo** 音质处理一首 4 分钟的歌约需 12 秒，分为 6 条音轨，音轨之间的串音会稍多一些。没有 NVIDIA 显卡时默认使用它：Ensaia 会先试用电脑的显卡（AMD、Intel 或其他，通过 DirectX 12），更快就用显卡，否则用处理器，约需 3 分钟（在 Ryzen 5 5600X 上测得）。对 AMD 和 Intel 的支持是新功能，尚未在这些显卡上实测。

## 安装

在 [Releases](https://github.com/littlerogger/ensaia/releases/latest) 页面下载最新版本。

**Windows**

需要 64 位的 Windows 10 或 11，以及约 6 GB 可用空间。推荐使用 NVIDIA 显卡，但不是必须的：没有时，Turbo 音质在 Ryzen 5 5600X 上每首歌约需 3 分钟。

1. 下载 `Ensaia-Setup-x.y.z.exe` 并打开。
2. 由于安装程序没有付费的数字签名，Windows 可能会显示蓝色的 **“Windows 已保护你的电脑”** 提示。点击 **更多信息**，再点击 **仍要运行**。
3. Ensaia 只为当前用户安装，不需要管理员权限。卸载请到 Windows 设置 > 应用。
4. 第一次分离时，应用会下载分离引擎(Python 和相关库，约 3 GB)和模型(1.6 GB)，进度显示在队列中。

**Android**

需要 Android 8 或更高版本，64 位处理器。

1. 在手机上下载 `Ensaia-Android-x.y.z.apk` 并打开。
2. 如果 Android 提示，请允许浏览器或文件管理器 **安装未知应用**。
3. 更新时直接覆盖安装新版本，歌曲会保留在手机上。

**更新：** 应用打开时会在 GitHub 上检查是否有新版本，并显示下载链接。

## 编译

需要：JDK 21、Android SDK（API 36）、用于 Windows 安装程序的 [uv](https://github.com/astral-sh/uv) 和 [Inno Setup 6](https://jrsoftware.org/isinfo.php)，以及开发电脑引擎所需的 Python 3.14 和 NVIDIA 显卡。

| 文件夹 | 内容 |
|---|---|
| `android/` | Android 应用（Kotlin、Jetpack Compose、ONNX Runtime） |
| `desktop/` | Windows 应用（Kotlin、Compose for Desktop）和同步服务器 |
| `engine/` | 分离引擎和导出转换器（Python、PyTorch、audio-separator） |
| `cloud/` | 已暂停的云端分离实验 |

**Android**
1. 下载 HT-Demucs 的 ONNX 模型（`htdemucs_fp16weights.onnx`，MIT 许可证），保存为 `android/app/src/main/assets/htdemucs.onnx`。
2. `cd android && ./gradlew assembleDebug`

**电脑引擎：** 安装后的应用会自动下载引擎。开发时，按照 [`engine/requirements.txt`](../engine/requirements.txt) 开头的命令在 `.tools/pyenv-sep` 中创建环境；从项目内运行的应用会使用该环境和 `.tools/sep-models` 中的模型。

**Windows 应用**
1. 把 `uv.exe` 放到 `.tools/uv/`，把 Inno Setup 放到 `.tools/innosetup/`（JDK 在 `.tools/jdk-21.0.13+9`）。
2. 运行 `desktop/Gerar instalador.ps1 -Version x.y.z`。它会在 `desktop/build/installer/` 中生成应用和安装程序；加上 `-Install` 还会安装到本机。
3. 修改应用文字后，运行 `python desktop/check-strings.py` 检查是否都已翻译。

## 遇到问题？

Ensaia 仍在测试中，每一条反馈都很有帮助。

1. 在应用中打开 **Settings > About and support**，点击 **Copy support info**。它会复制版本、设备和应用最近的错误，不包含歌曲或个人数据。
2. 点击 **Report a problem**(或打开 [Issues](https://github.com/littlerogger/ensaia/issues/new/choose))，描述发生了什么并粘贴这些信息。需要一个免费的 GitHub 账号；如果没有，请把反馈发给分享这个应用给你的人。

电脑上的错误日志位于 `%USERPROFILE%\Ensaia\ensaia.log`。

> 应用没有中文界面，上面的菜单名称来自英文版。

## 常见问题

**需要显卡吗？** 不是必须的。有 NVIDIA 显卡时，电脑分离一首歌需要 1 到 2 分钟，Turbo 约 12 秒；没有时，Turbo 在处理器上约需 3 分钟。手机可以独立分离，速度较慢，分为 4 条音轨。

**能配合声卡使用吗？** 可以，在设置中选择输出即可。Ensaia 使用普通的 Windows 音频（不是 ASIO）。

**能把节奏吉他和主音吉他分开吗？** 暂时不能。目前还没有可靠的开源模型能做到，所以吉他会分在同一条音轨里。

**我的音乐会被传到服务器吗？** 不会。分离在你的电脑或手机上完成，同步也只在两台设备之间通过你的网络直接进行。

## 注意事项

- Ensaia 是用于 **音乐练习** 的工具。请尊重歌曲的版权，以及歌曲来源服务的使用条款。
- 同步服务器只在本地网络中工作，**只响应你允许过的手机**。从手机发送的文件上限为 300 MB。
- 应用打开时会向 GitHub 查询是否有新版本，不会发送你的任何数据。

## 许可证

[GPL-3.0](../LICENSE)。Ensaia 使用了 [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor)（GPL-3.0）、[audio-separator](https://github.com/nomadkaraoke/python-audio-separator)（MIT）、[Demucs](https://github.com/facebookresearch/demucs)（MIT）、[ONNX Runtime](https://github.com/microsoft/onnxruntime)（MIT）、[PyTorch](https://github.com/pytorch/pytorch)（BSD）、[Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform)（Apache-2.0）、[IBM Plex Sans](https://github.com/IBM/plex)（OFL-1.1）等项目。
