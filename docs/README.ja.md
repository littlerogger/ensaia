<p align="center"><img src="icone.png" width="96" alt="Ensaia のアイコン"></p>

<h1 align="center">Ensaia</h1>
<p align="center"><b>どんな曲もパートごとに分けて、一緒に練習しよう。</b></p>
<p align="center">
<a href="../README.md">Português</a> ·
<a href="README.en.md">English</a> ·
<a href="README.es.md">Español</a> ·
<a href="README.fr.md">Français</a> ·
<a href="README.de.md">Deutsch</a> ·
<a href="README.it.md">Italiano</a> ·
<b>日本語</b> ·
<a href="README.zh-CN.md">中文</a>
</p>

---

**Ensaia**(ブラジル・ポルトガル語で「練習して」の意味)は、Android と Windows で使えるミュージシャン向けのアプリです。どんな曲でも、ボーカル、ドラム、ベース、ギター、キーボードといった楽器ごとのトラックに分けます。自分のパートをミュートして、バンドと一緒にいるように残りの音に合わせて演奏できます。

処理はすべて自分の端末で行います。サブスクリプションもアカウントも不要で、音楽が第三者のサーバーにアップロードされることもありません。

<p align="center"><a href="https://github.com/littlerogger/ensaia/releases/latest"><b>⬇️ Windows 版と Android 版をダウンロード</b></a></p>

> **テスト版です。** Ensaia は現在、少人数のミュージシャンがテストしています。問題があれば[こちらから教えてください](https://github.com/littlerogger/ensaia/issues/new/choose)。アプリの画面はポルトガル語、英語、スペイン語に対応しています。

<p align="center"><img src="pc-player.jpg" alt="6 トラックに分離された Windows 版 Ensaia のプレイヤー"></p>

## 主な特長

- 🎚️ **PC では 7 トラック:** リードボーカル、バックコーラス、ドラム、ベース、ギター、ピアノ/キーボード、その他。PC なしのスマホでは 4 トラック。
- 🎸 **担当パートのモード:** ボーカル、ドラム、ベース、ギター、キーボード。どの曲も自分のパートを抜いた状態で開きます。
- 🥁 **スマートメトロノーム:** 曲そのものの BPM と拍を検出してクリックを鳴らします。始める前に 4 拍または 8 拍のカウントインも可能。
- 🐢 **テンポとキーを別々に変更:** キーを変えずにソロを遅くしたり、テンポを変えずにキーを変えたりできます。
- 🔁 **区間ループ** で同じ部分を何度でも繰り返し練習。
- 📋 **セットリストとステージモード:** ライブの曲順を組んで順番に演奏。ライブ用の全画面表示もあります。
- 💾 **曲ごとに設定を記憶:** 音量、ミュート、メトロノーム、キー、テンポ、ループ。
- 🔎 **YouTube Music を検索**。アルバム全体も取り込めます(アルバムはそのままセットリストになります)。
- 🔄 **家の Wi-Fi で PC とスマホを同期**。
- 📤 WAV、FLAC、MP3 で **書き出し**。トラックを DAW に直接ドラッグすることもできます。

## Windows アプリ

PC 版はスタジオのような見た目です。楽器ごとにカラーの波形トラックが並び、検出した拍から小節ルーラーを表示します。

**DAW スタイルのプレイヤー**
- 各トラックに音量、**M**(ミュート)、**S**(ソロ)、**パン**、レベルメーター。
- 波形やルーラーをクリックするとその位置へジャンプ。ルーラー上をドラッグするとループを設定できます。
- 下部バーには再生、前の曲・次の曲、ループ、メトロノーム、キー、テンポ、全体音量。
- 出力先は設定で選べます。**テスト** ボタンでその出力からビープ音が鳴ります。

**ライブラリ、検索、キュー**

<p align="center"><img src="pc-biblioteca.jpg" alt="Windows 版 Ensaia のライブラリ"></p>

- BPM、トラック数、長さが並ぶ **ライブラリ** と絞り込み。
- 曲、アルバム、動画を **検索**。ワンクリックでダウンロードして分離します。
- PC から **ファイルを追加**: MP3、M4A、WAV、FLAC、OGG、MP4 など。
- 分離の進み具合がわかる **キュー**。曲はグラフィックカード(NVIDIA、Turbo 音質なら AMD/Intel も可)またはプロセッサーで 1 曲ずつ分離されます。

**書き出し**

<p align="center"><img src="pc-exportar.jpg" width="420" alt="書き出しウィンドウ"></p>

- **トラック別**(トラックごとに 1 ファイル、どれを書き出すか選べます)または **現在のミックス**(いま聴いている音を 1 ファイルに)。
- **WAV** と **FLAC** は 24 ビット、**MP3** は 320 kbps。キーやテンポを変えていれば、それをファイルに反映できます。
- トラックの **⋮⋮** ハンドルをドラッグすると、Reaper、FL Studio、Ableton やフォルダにそのまま渡せます。

**ステージモード**

<p align="center"><img src="pc-palco.jpg" alt="全画面のステージモード"></p>

ライブ用の全画面表示です。
- 曲名を大きく表示
- BPM(テンポ変更を反映)と残り時間
- 拍ごとに点滅するライト(各小節の 1 拍目はより強く)とカウントインの数字
- 横に表示されるセットリスト全体(演奏中の曲を強調)。

矢印キーで曲を切り替え、Esc で終了します。

**いつでもそばに:** Ensaia は Windows と一緒に起動し、時計の横にアイコンとして常駐します。ウィンドウを閉じても隠れるだけで、曲の分離やスマホとの同期は続きます。完全に終了するには、アイコンの **Sair**(終了)を選びます。

**キーボードショートカット**

| キー | 動作 |
|---|---|
| スペース | 再生 / 一時停止 |
| ← / → | 5 秒戻る / 進む |
| Home | 最初に戻る |
| 1〜7 | そのトラックをミュート |
| M | メトロノームのオン / オフ |
| L | 4 小節ループ / ループ解除 |
| ↑ / ↓ | 全体音量 |
| PgUp / PgDn | セットリストの前の曲 / 次の曲 |
| P | ステージモード(Esc で終了) |
| Ctrl+E | 書き出し |

## Android アプリ

<p align="center">
  <img src="celular-player.png" width="250" alt="スマホ版 Ensaia のプレイヤー">
  <img src="celular-palco.png" width="250" alt="スマホのステージモード">
  <img src="celular-biblioteca.png" width="250" alt="スマホのライブラリ">
</p>

- フェーダー、レベルメーター、トラックごとの **M** と **S** を備えたミキサー。4 トラックを超えると横にスクロールします。
- スマートメトロノーム、カウントイン、テンポ、キー、ループ、WAV 書き出し。
- ライブラリ、ドラッグで並べ替えられるセットリスト、キュー、YouTube Music 検索。
- PC がなくても **スマホだけで分離** できます。1 曲数分で、4 トラックに分かれます。
- 画面はポルトガル語、英語、スペイン語。スマホの言語に合わせて切り替わります(設定で変更可能)。

## PC とスマホの連携

同じ Wi-Fi につながっていて、PC で Ensaia が起動していれば:

1. スマホが自動で PC を見つけます。初回はライブラリ上部の **「PC に接続」** をタップします。PC にスマホと同じ 4 桁のコードが表示されるので、**許可** か **拒否** を選びます。許可したスマホだけが同期でき、設定からいつでも削除できます。
2. PC の曲がスマホに **「パソコン上 · タップしてダウンロード」** として表示されます。欲しい曲だけダウンロードできます。セットリストではボタン 1 つで全曲ダウンロードでき、ライブ前に便利です。
3. **セットリスト** と **曲ごとの設定** は両方で同じに保たれます。両方の端末で変更した場合は、新しいほうの変更が優先されます。
4. **パソコン** モード(スマホの設定)では、スマホで追加した曲が PC のキューに送られ、7 トラックに分離されて戻ってきます。

## 分離のしくみ

| 場所 | モデル | トラック |
|---|---|---|
| PC(NVIDIA GPU) | BS-Roformer でボーカルを分離 → Mel-Roformer でリードとコーラスに分割 → HT-Demucs 6 で楽器を分離 | 7(16 ビット FLAC) |
| スマホ | ONNX 版 HT-Demucs をスマホのプロセッサで実行 | 4 |

RTX 3060 の場合、3〜5 分の曲で 1〜2 分かかります。BPM と拍は、主にドラムとベースのトラックから検出します。

音質 **Turbo** なら 4 分の曲が約 12 秒で終わります(6 トラック、トラック間の音漏れは少し増えます)。NVIDIA のカードがない PC ではこれが初期設定です。PC のグラフィックカード(AMD、Intel など、DirectX 12 経由)を試し、速ければそれを使い、そうでなければプロセッサーで約 3 分かかります(Ryzen 5 5600X で測定)。AMD と Intel への対応は新しく、実際のカードではまだ試していません。

## インストール

最新版は [Releases](https://github.com/littlerogger/ensaia/releases/latest) ページからダウンロードできます。

**Windows**

64 ビット版の Windows 10 または 11 と、約 6 GB の空き容量が必要です。NVIDIA のグラフィックカードを推奨しますが、必須ではありません。ない場合、Turbo 音質は Ryzen 5 5600X で 1 曲約 3 分です。

1. `Ensaia-Setup-x.y.z.exe` をダウンロードして開きます。
2. インストーラーに有料のデジタル署名がないため、青い **「Windows によって PC が保護されました」** という警告が出ることがあります。**詳細情報** をクリックし、**実行** を押してください。
3. Ensaia は管理者権限なしで、自分のユーザーだけにインストールされます。アンインストールは Windows の設定 > アプリから行えます。
4. 最初の分離のときに、アプリが分離エンジン(Python とライブラリ、約 3 GB)とモデル(1.6 GB)をダウンロードします。進み具合はキューに表示されます。

**Android**

Android 8 以降、64 ビットのプロセッサーが必要です。

1. スマホで `Ensaia-Android-x.y.z.apk` をダウンロードして開きます。
2. Android に聞かれたら、ブラウザーやファイルアプリに **提供元不明のアプリのインストール** を許可します。
3. 更新するときは、新しいバージョンを上書きでインストールします。曲はスマホに残ります。

**アップデート:** アプリは起動時に GitHub で新しいバージョンがあるか確認し、あればダウンロード用のリンクを表示します。

## ビルド

必要なもの: JDK 21、Android SDK(API 36)、Windows インストーラー用の [uv](https://github.com/astral-sh/uv) と [Inno Setup 6](https://jrsoftware.org/isinfo.php)、PC エンジンの開発には Python 3.14 と NVIDIA GPU。

| フォルダ | 内容 |
|---|---|
| `android/` | Android アプリ(Kotlin、Jetpack Compose、ONNX Runtime) |
| `desktop/` | Windows アプリ(Kotlin、Compose for Desktop)と同期サーバー |
| `engine/` | 分離エンジンと書き出し用コンバーター(Python、PyTorch、audio-separator) |
| `cloud/` | クラウドでの分離を試した実験(休止中) |

**Android**
1. HT-Demucs の ONNX モデル(`htdemucs_fp16weights.onnx`、MIT ライセンス)をダウンロードし、`android/app/src/main/assets/htdemucs.onnx` として保存します。
2. `cd android && ./gradlew assembleDebug`

**PC エンジン:** インストールしたアプリはエンジンを自動でダウンロードします。開発する場合は [`engine/requirements.txt`](../engine/requirements.txt) の冒頭にあるコマンドで `.tools/pyenv-sep` に環境を作ってください。プロジェクト内から起動したアプリはその環境と `.tools/sep-models` のモデルを使います。

**Windows アプリ**
1. `uv.exe` を `.tools/uv/` に、Inno Setup を `.tools/innosetup/` に置きます(JDK は `.tools/jdk-21.0.13+9`)。
2. `desktop/Gerar instalador.ps1 -Version x.y.z` を実行します。アプリとインストーラーが `desktop/build/installer/` に作られます。`-Install` を付けるとこの PC にもインストールします。
3. アプリの文言を変えたら `python desktop/check-strings.py` を実行し、すべて翻訳されているか確認します。

## 問題が見つかったら

Ensaia はまだテスト中なので、どんな報告も助かります。

1. アプリで **Settings > About and support** を開き、**Copy support info** をタップします。バージョン、端末、アプリの最近のエラーがコピーされます(曲や個人情報は含まれません)。
2. **Report a problem** をタップ(または [Issues](https://github.com/littlerogger/ensaia/issues/new/choose) を開き)、何が起きたかを書いて、コピーした情報を貼り付けてください。無料の GitHub アカウントが必要です。お持ちでない場合は、アプリを教えてくれた人に送ってください。

PC のエラーログは `%USERPROFILE%\Ensaia\ensaia.log` にあります。

> アプリは日本語に対応していないため、上のメニュー名は英語版のものです。

## よくある質問

**グラフィックカードは必要?** 必須ではありません。NVIDIA のカードがあれば PC は 1 曲を 1〜2 分、Turbo なら約 12 秒で分離します。ない場合、Turbo はプロセッサーで約 3 分です。スマホは単独で分離できます(時間がかかり、4 トラック)。

**オーディオインターフェースで使える?** 使えます。設定で出力先を選んでください。Ensaia は通常の Windows オーディオを使います(ASIO ではありません)。

**リズムギターとリードギターを分けられる?** まだできません。そのための信頼できるオープンなモデルがないため、ギターは 1 トラックになります。

**音楽がどこかのサーバーに送られる?** いいえ。分離は PC かスマホで行われ、同期も自宅のネットワーク内で 2 台の間で直接行われます。

## 注意事項

- Ensaia は **音楽練習** のためのツールです。楽曲の権利と、曲の入手元サービスの利用規約を守ってください。
- 同期サーバーはローカルネットワーク内だけで動作し、**許可したスマホにだけ応答します**。スマホから送れるファイルは 300 MB までです。
- アプリは起動時に、新しいバージョンがあるかを GitHub に問い合わせます。あなたのデータは送信されません。

## ライセンス

[GPL-3.0](../LICENSE)。Ensaia は [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor)(GPL-3.0)、[audio-separator](https://github.com/nomadkaraoke/python-audio-separator)(MIT)、[Demucs](https://github.com/facebookresearch/demucs)(MIT)、[ONNX Runtime](https://github.com/microsoft/onnxruntime)(MIT)、[PyTorch](https://github.com/pytorch/pytorch)(BSD)、[Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform)(Apache-2.0), [IBM Plex Sans](https://github.com/IBM/plex) (OFL-1.1)などを使用しています。
