<p align="center"><img src="docs/icone.png" width="96" alt="Ícone do Ensaia"></p>

<h1 align="center">Ensaia</h1>
<p align="center"><b>Separe qualquer música em faixas e ensaie junto.</b></p>
<p align="center">
<b>Português</b> ·
<a href="docs/README.en.md">English</a> ·
<a href="docs/README.es.md">Español</a> ·
<a href="docs/README.fr.md">Français</a> ·
<a href="docs/README.de.md">Deutsch</a> ·
<a href="docs/README.it.md">Italiano</a> ·
<a href="docs/README.ja.md">日本語</a> ·
<a href="docs/README.zh-CN.md">中文</a>
</p>

---

O **Ensaia** é um app para músicos, para Android e Windows. Ele pega qualquer música e separa cada instrumento numa faixa própria: voz, bateria, baixo, guitarra, teclado. Aí você tira o seu instrumento e toca por cima, como se estivesse com a banda.

Tudo roda no seu aparelho. Não tem assinatura, conta nem envio das suas músicas para servidores de terceiros.

<p align="center"><a href="https://github.com/littlerogger/ensaia/releases/latest"><b>⬇️ Baixar para Windows e Android</b></a></p>

> O app está disponível em **português, inglês e espanhol**. Achou algum problema? [Conte aqui](https://github.com/littlerogger/ensaia/issues/new/choose).

<p align="center"><img src="docs/pc-player.jpg" alt="Player do Ensaia no Windows com faixas separadas"></p>

## Destaques

- 🎚️ **7 faixas no PC:** voz principal, backing vocals, bateria, baixo, guitarra, piano/teclado e outros. No celular, sem PC, são 4.
- 🎸 **Modo do seu instrumento:** cantor, baterista, baixista, guitarrista ou tecladista. Toda música já abre sem a sua parte.
- 🎼 **Detecção de tom e BPM:** identifica o tom musical (atualizado em tempo real ao transpor) e as batidas da própria música para o metrônomo e a contagem de 4 ou 8 tempos.
- 🐢 **Velocidade e tom independentes:** desacelere um solo sem mudar o tom, ou mude o tom sem mudar a velocidade.
- 🔁 **Zoom e loop de trechos:** aproxime a linha do tempo e arraste as alças A/B para treinar a mesma parte quantas vezes precisar.
- 📋 **Setlists e modo palco:** monte o repertório do show e toque em ordem, com uma tela cheia de alto contraste feita para usar ao vivo.
- 💾 **Cada música lembra como você deixou:** volumes, mute, pan, metrônomo, tom, velocidade e loop.
- 🔎 **Busca no YouTube Music**, inclusive álbuns inteiros (o álbum vira uma setlist).
- 🔄 **PC e celular sincronizados** pelo Wi-Fi de casa.
- 📤 **Exportação** em WAV, FLAC ou MP3, ou arraste a faixa direto para o seu programa de música.

## App do Windows

O app do PC tem cara de estúdio: uma trilha por instrumento, com a forma de onda colorida, e uma régua de compassos baseada nas batidas detectadas.

**Player estilo DAW**
- Cada trilha tem volume, **M** (mute), **S** (solo), **pan** (esquerda/direita) e medidor de nível; clique duas vezes num controle para voltar ao padrão, ou use **Resetar mix**.
- Clique na forma de onda, na faixa do metrônomo, na régua ou na barra de progresso inferior para pular para qualquer ponto.
- Use **Ctrl + scroll** (ou os botões da régua) para aproximar a linha do tempo, arraste na régua para criar um loop e ajuste as bordas **A/B** direto nela.
- O cabeçalho e a barra inferior mostram o **tom musical** detectado, o **BPM** (ajustado pela velocidade), transposição e controle de velocidade.
- Escolha a saída de som em **Ajustes > Áudio**, com um botão **Testar** que toca um bipe nela.

**Biblioteca, busca e fila**

<p align="center"><img src="docs/pc-biblioteca.jpg" alt="Biblioteca do Ensaia no Windows"></p>

- **Biblioteca** ordenável por Título, Tom, BPM, Faixas, Duração ou data, com filtro rápido e menu para tocar, adicionar à setlist, exportar ou abrir a pasta.
- **Arraste e solte** arquivos de áudio (ou pastas) direto na janela para adicionar e separar na hora, ou use **Adicionar arquivo** (MP3, M4A, WAV, FLAC, OGG, MP4 e outros formatos).
- **Buscar** em Músicas, Álbuns ou Vídeos no YouTube Music. Um clique baixa e separa a música.
- **Fila** mostrando o andamento de cada separação. As músicas são separadas uma por vez, na placa de vídeo (NVIDIA, ou AMD/Intel na qualidade Turbo) ou no processador.

**Exportar**

<p align="center"><img src="docs/pc-exportar.jpg" width="420" alt="Janela de exportação"></p>

- **Faixas separadas** (um arquivo por faixa, você escolhe quais) ou **Mixagem atual** (um arquivo com o que você está ouvindo).
- **WAV** e **FLAC** em 24 bits, **MP3** em 320 kbps. Se você mudou o tom ou a velocidade, dá para aplicar a mudança no arquivo.
- Arraste o pegador **⋮⋮** de uma trilha para soltar a faixa direto no Reaper, FL Studio, Ableton ou numa pasta.

**Modo palco**

<p align="center"><img src="docs/pc-palco.jpg" alt="Modo palco em tela cheia"></p>

Tela cheia OLED de alto contraste para usar ao vivo, com:
- a setlist inteira ao lado, com a música da vez em destaque, e o nome da música bem grande;
- barra visual de **4 tempos** que acende a cada batida (destacando o tempo 1) e números da contagem;
- **BPM**, **tom musical** (já ajustado pela transposição) e tempo restante;
- barra de progresso clicável com região de loop e botões rápidos para **Metrônomo**, **Loop** e o instrumento do seu modo.

As setas trocam de música e **Esc** sai (preservando o tamanho anterior da janela).

**Ajustes organizados em abas**: *Separação*, *Áudio*, *Celular*, *Atalhos*, *Idioma* e *Sobre e suporte*.

**Sempre por perto:** o Ensaia abre junto com o Windows, minimizado como ícone perto do relógio. Fechar a janela só esconde o app: ele continua separando músicas e atendendo o celular. Para fechar de vez, use **Sair** no ícone.

**Atalhos de teclado**

| Tecla | O que faz |
|---|---|
| Espaço | Tocar / pausar |
| ← / → | Voltar / avançar 5 segundos |
| Home | Voltar ao começo |
| 1 a 7 | Mutar a faixa correspondente |
| Shift + 1..7 | Solar a faixa correspondente |
| 0 | Desmutar e tirar o solo de todas as faixas |
| M | Ligar / desligar o metrônomo |
| L | Repetir 4 compassos / tirar o loop |
| ↑ / ↓ | Volume geral |
| PgUp / PgDn | Música anterior / próxima da setlist |
| Ctrl + scroll | Aproximar ou afastar a linha do tempo |
| P | Modo palco (Esc sai) |
| Ctrl+E | Exportar |

## App do Android

<p align="center">
  <img src="docs/celular-player.png" width="250" alt="Player do Ensaia no celular">
  <img src="docs/celular-palco.png" width="250" alt="Modo palco no celular">
  <img src="docs/celular-biblioteca.png" width="250" alt="Biblioteca no celular">
</p>

- **Player de estúdio** com faders, medidores de nível, formas de onda, **M** e **S** por faixa e **modo paisagem estilo DAW**.
- **Modo palco OLED** para usar ao vivo no suporte, com barra de 4 tempos, tom musical, BPM, tempo restante e próxima música.
- Metrônomo inteligente, contagem, velocidade, tom musical detectado, loop e exportação em WAV.
- Biblioteca, setlists com arrastar para reordenar, fila e busca no YouTube Music.
- **Separa no próprio celular**, mesmo sem PC por perto, usando os núcleos rápidos do processador.
- Em português, inglês e espanhol, seguindo o idioma do celular (dá para trocar em Configurações).

## Como o PC e o celular conversam

Com os dois no mesmo Wi-Fi e o Ensaia aberto no PC:

1. O celular encontra o PC sozinho. Na primeira vez, toque em **"Conectar ao PC"** no topo da biblioteca: o PC mostra uma janela com um código de 4 dígitos, o mesmo que aparece no celular, e você escolhe **Permitir** ou **Recusar**. Só celulares autorizados sincronizam, e dá para remover qualquer um em Ajustes > Celular, no PC.
2. As músicas do PC aparecem no celular com **"No computador · toque para baixar"**. Você baixa só as que quiser. Numa setlist, um botão baixa todas de uma vez, útil antes de um show.
3. **Setlists** e **configurações de cada música** ficam iguais nos dois. Se você mudar nos dois aparelhos, vale a alteração mais recente.
4. No modo **Computador** (Configurações do celular), as músicas que você adiciona no celular vão para a fila do PC, que separa em 7 faixas e devolve.

## Como funciona a separação

| Onde | Modelos | Faixas |
|---|---|---|
| PC (placa NVIDIA) | BS-Roformer separa a voz → Mel-Roformer divide a voz em principal e backing → HT-Demucs 6 separa os instrumentos | 7, em FLAC 16 bits |
| Celular | HT-Demucs em ONNX, rodando no processador do celular | 4 |

Numa RTX 3060, uma música de 3 a 5 minutos leva de 1 a 2 minutos. O BPM e as batidas são detectados a partir das próprias faixas, principalmente da bateria e do baixo.

A qualidade **Turbo** leva cerca de 12 segundos para uma música de 4 minutos, em 6 faixas e com um pouco mais de som vazando entre elas. Sem placa NVIDIA ela é o padrão: o Ensaia testa a placa de vídeo do PC (AMD, Intel ou outra, pelo DirectX 12) e a usa se ela for mais rápida; senão usa o processador, em cerca de 3 minutos (medido num Ryzen 5 5600X). O uso de placas AMD e Intel é novo e ainda não foi testado numa delas.

## Instalar

Baixe a última versão na página de [Releases](https://github.com/littlerogger/ensaia/releases/latest).

**Windows**

Precisa de Windows 10 ou 11 de 64 bits e uns 6 GB livres. Placa de vídeo NVIDIA é recomendada, mas não obrigatória: sem ela, a qualidade Turbo leva cerca de 3 minutos por música num Ryzen 5 5600X.

1. Baixe o `Ensaia-Setup-x.y.z.exe` e abra.
2. O Windows deve mostrar o aviso azul **"O Windows protegeu o computador"**, porque o instalador não tem uma assinatura digital paga. Clique em **Mais informações** e depois em **Executar assim mesmo**.
3. O Ensaia instala só para o seu usuário, sem pedir administrador. Para desinstalar, use Configurações > Apps do Windows.
4. Na primeira separação, o app baixa o motor (Python e bibliotecas, cerca de 3 GB) e os modelos (1,6 GB). O progresso aparece na fila.

**Android**

Precisa de Android 8 ou mais novo, com processador de 64 bits.

1. No celular, baixe o `Ensaia-Android-x.y.z.apk` e abra o arquivo.
2. Se o Android pedir, permita que o navegador ou o app de arquivos **instale apps desconhecidos**.
3. Para atualizar, instale a versão nova por cima. As músicas continuam no celular.

**Atualizações:** ao abrir, tanto o app do Windows quanto o do Android conferem no GitHub se há uma versão nova e baixam/iniciam a atualização direto dentro do aplicativo.

## Compilar

Os workflows do GitHub Actions (`.github/workflows/android.yml` e `.github/workflows/windows.yml`) compilam e anexam automaticamente o `.apk` assinado e o instalador `.exe` a cada nova Release.

Requisitos para compilar localmente: JDK 21, Android SDK (API 36), [uv](https://github.com/astral-sh/uv) e [Inno Setup 6](https://jrsoftware.org/isinfo.php) para o instalador do Windows, e Python 3.14 com uma placa NVIDIA para desenvolver o motor do PC.

| Pasta | O que é |
|---|---|
| `android/` | App Android (Kotlin, Jetpack Compose, ONNX Runtime) |
| `desktop/` | App do Windows (Kotlin, Compose for Desktop) e o servidor de sincronização |
| `engine/` | Motor de separação e conversão de exportação (Python, PyTorch, audio-separator) |
| `cloud/` | Experimento (pausado) de separação na nuvem |

**Android**
1. Baixe o modelo HT-Demucs em ONNX (`htdemucs_fp16weights.onnx`, licença MIT) e salve como `android/app/src/main/assets/htdemucs.onnx`.
2. `cd android && ./gradlew assembleDebug`

**Motor do PC:** o app instalado baixa o motor sozinho. Para desenvolver, crie o ambiente com os comandos no topo de [`engine/requirements.txt`](engine/requirements.txt) em `.tools/pyenv-sep`; o app rodado de dentro do projeto usa esse ambiente e os modelos em `.tools/sep-models`.

**App do Windows**
1. Ponha o `uv.exe` em `.tools/uv/` e o Inno Setup em `.tools/innosetup/` (o JDK fica em `.tools/jdk-21.0.13+9`).
2. Rode `desktop/Gerar instalador.ps1 -Version x.y.z`. Ele gera o app e o instalador em `desktop/build/installer/`; com `-Install`, já instala neste PC.
3. Depois de mudar textos do app, rode `python desktop/check-strings.py` para conferir se tudo tem tradução.

## Encontrou um problema?

Cada relato ajuda a melhorar o Ensaia.

1. No app, abra **Sobre e suporte** (no PC em **Ajustes**, no celular em **Configurações**) e toque em **Copiar informações para suporte**. Isso copia a versão, o aparelho e os últimos erros do app, sem músicas nem dados pessoais.
2. Toque em **Relatar um problema** (ou abra as [Issues](https://github.com/littlerogger/ensaia/issues/new/choose)), conte o que aconteceu e cole as informações. Precisa de uma conta gratuita no GitHub; se você não tiver, mande o relato para quem te passou o app.

No PC, o registro de erros fica em `%USERPROFILE%\Ensaia\ensaia.log`.

## Perguntas frequentes

**Preciso de placa de vídeo?** Não. Com uma placa NVIDIA, o PC separa uma música em 1 a 2 minutos, ou uns 12 segundos na Turbo; sem ela, a Turbo leva cerca de 3 minutos no processador. O celular separa sozinho, mais devagar e em 4 faixas.

**Funciona com interface de áudio?** Funciona. Escolha a saída em Ajustes > Áudio. O Ensaia usa o som normal do Windows (não o ASIO).

**Dá para separar guitarra base e guitarra solo?** Ainda não. Não há um modelo aberto confiável para isso. A guitarra sai numa faixa só.

**Minhas músicas vão para algum servidor?** Não. A separação acontece no seu PC ou no seu celular, e a sincronização é direta entre os dois, pela sua rede.

## Avisos

- O Ensaia é uma ferramenta de **estudo musical**. Respeite os direitos das músicas e os termos de uso dos serviços de onde elas vêm.
- O servidor de sincronização funciona só na rede local e **só atende celulares que você autorizou**. Arquivos enviados pelo celular têm limite de 300 MB.
- Ao abrir, o app consulta o GitHub para saber se há versão nova. Nenhum dado seu é enviado nessa consulta.

## Licença

[GPL-3.0](LICENSE). O Ensaia usa, entre outros, [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPL-3.0), [audio-separator](https://github.com/nomadkaraoke/python-audio-separator) (MIT), [Demucs](https://github.com/facebookresearch/demucs) (MIT), [ONNX Runtime](https://github.com/microsoft/onnxruntime) (MIT), [PyTorch](https://github.com/pytorch/pytorch) (BSD), [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) (Apache-2.0) e a fonte [IBM Plex Sans](https://github.com/IBM/plex) (OFL-1.1).
