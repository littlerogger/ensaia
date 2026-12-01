<p align="center"><img src="docs/icone.png" width="96" alt="Ícone do Ensaia"></p>

<h1 align="center">Ensaia</h1>
<p align="center"><b>Separe qualquer música em faixas e ensaie junto.</b><br>
App para Android e Windows feito para músicos: tire a bateria, o baixo ou a voz de uma música e toque por cima.</p>

---

## O que ele faz

- **Separa a música em faixas.** No PC (com placa de vídeo NVIDIA) são 7: voz, backing vocals, bateria, baixo, guitarra, piano/teclado e outros. No celular, sem PC, são 4.
- **Mesa de som:** volume, mute e solo por faixa (e pan no PC), com medidores de nível.
- **Metrônomo inteligente:** detecta o BPM e as batidas da música, com contagem de 4 ou 8 antes de começar.
- **Velocidade e tom** sem mudar um do outro, e **loop** de um trecho.
- **Setlists** para tocar em ordem, como num show, e **modo palco** em tela cheia no PC.
- **Configurações por música:** cada música lembra como você deixou o mix.
- **Busca no YouTube Music**, inclusive álbuns inteiros (o álbum vira uma setlist).
- **Exportar** faixas ou a mixagem em WAV, FLAC (24 bits) ou MP3 (320 kbps), ou arrastar a faixa direto para o seu programa de música.
- **PC e celular sincronizados pelo Wi-Fi de casa:** a biblioteca do PC aparece no celular, você baixa só as músicas que quiser, e setlists e configurações ficam iguais nos dois (vale a alteração mais recente).

<p align="center"><img src="docs/celular-player.png" width="300" alt="Player do Ensaia no celular com 7 faixas"></p>

## Como está organizado

| Pasta | O que é |
|---|---|
| `android/` | App Android (Kotlin, Jetpack Compose). Separa no próprio celular com HT-Demucs em ONNX. |
| `desktop/` | App do Windows (Kotlin, Compose for Desktop): player estilo DAW, biblioteca, fila, setlists e o servidor que o celular usa para sincronizar. |
| `engine/` | Motor de separação do PC em Python (PyTorch + CUDA): BS-Roformer para a voz, Mel-Roformer para separar voz principal e backing, HT-Demucs 6 para os instrumentos. Também converte as exportações. |
| `cloud/` | Experimento (pausado) para separar na nuvem pelo Modal. |

## Compilar

Requisitos: JDK 21, Android SDK (API 36), Python 3.14 e uma placa NVIDIA para o motor do PC.

**Android**
1. Baixe o modelo `htdemucs_fp16weights.onnx` (HT-Demucs em ONNX, licença MIT) e salve como `android/app/src/main/assets/htdemucs.onnx`.
2. `cd android && ./gradlew assembleDebug`

**Motor do PC**: siga os comandos no topo de [`engine/requirements.txt`](engine/requirements.txt). Os modelos são baixados sozinhos na primeira separação, para `.tools/sep-models`.

**App do Windows**
1. `cd desktop && ./gradlew createDistributable`
2. Rode `desktop/Instalar Ensaia.ps1`: instala para o seu usuário, cria os atalhos e deixa o app abrindo junto com o Windows, minimizado perto do relógio.

O app do PC procura o motor na pasta do projeto (passada em `-Dstemlab.engine` no `build.gradle.kts`).

## Avisos

- O Ensaia é uma ferramenta de **estudo musical**. Respeite os direitos das músicas e os termos de uso dos serviços de onde elas vêm.
- O servidor de sincronização do PC ainda **não pede autorização**: qualquer celular com o Ensaia no mesmo Wi-Fi consegue sincronizar com ele.

## Licença

[GPL-3.0](LICENSE). O Ensaia usa o [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor), que é GPL-3.0.
