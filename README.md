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

> **Versão de teste.** O Ensaia está sendo testado por um grupo pequeno de músicos. Se algo der errado, [conte aqui](https://github.com/littlerogger/ensaia/issues/new/choose). O app está em português, inglês e espanhol.

<p align="center"><img src="docs/pc-player.jpg" alt="Player do Ensaia no Windows com 7 faixas separadas"></p>

## Destaques

- 🎚️ **7 faixas no PC:** voz principal, backing vocals, bateria, baixo, guitarra, piano/teclado e outros. No celular, sem PC, são 4.
- 🎸 **Modo do seu instrumento:** cantor, baterista, baixista, guitarrista ou tecladista. Toda música já abre sem a sua parte.
- 🥁 **Metrônomo inteligente:** detecta o BPM e as batidas da própria música e toca junto, com contagem de 4 ou 8 antes de começar.
- 🐢 **Velocidade e tom independentes:** desacelere um solo sem mudar o tom, ou mude o tom sem mudar a velocidade.
- 🔁 **Loop de trechos** para treinar a mesma parte quantas vezes precisar.
- 📋 **Setlists e modo palco:** monte o repertório do show e toque em ordem, com uma tela cheia feita para usar ao vivo.
- 💾 **Cada música lembra como você deixou:** volumes, mute, metrônomo, tom, velocidade e loop.
- 🔎 **Busca no YouTube Music**, inclusive álbuns inteiros (o álbum vira uma setlist).
- 🔄 **PC e celular sincronizados** pelo Wi-Fi de casa.
- 📤 **Exportação** em WAV, FLAC ou MP3, ou arraste a faixa direto para o seu programa de música.

## App do Windows

O app do PC tem cara de estúdio: uma trilha por instrumento, com a forma de onda colorida, e uma régua de compassos baseada nas batidas detectadas.

**Player estilo DAW**
- Cada trilha tem volume, **M** (mute), **S** (solo), **pan** (esquerda/direita) e medidor de nível.
- Clique na forma de onda ou na régua para pular para aquele ponto. Arraste na régua para marcar um loop.
- A barra de baixo tem play, música anterior e próxima, loop, metrônomo, tom, velocidade e volume geral.
- Escolha a saída de som em Configurações, com um botão **Testar** que toca um bipe nela. O Ensaia usa o som normal do Windows, então pode tocar na mesma interface de áudio que o Superior Drummer, o Addictive Drums ou outro VST usa pelo ASIO.

**Biblioteca, busca e fila**

<p align="center"><img src="docs/pc-biblioteca.jpg" alt="Biblioteca do Ensaia no Windows"></p>

- **Biblioteca** em lista, com BPM, número de faixas, duração e filtro.
- **Buscar** em Músicas, Álbuns ou Vídeos. Um clique baixa e separa a música.
- **Adicionar arquivo** do computador: MP3, M4A, WAV, FLAC, OGG, MP4 e outros formatos.
- **Fila** mostrando o andamento de cada separação. As músicas são separadas uma por vez, na placa de vídeo (ou no processador, se o PC não tiver placa NVIDIA).

**Exportar**

<p align="center"><img src="docs/pc-exportar.jpg" width="420" alt="Janela de exportação"></p>

- **Faixas separadas** (um arquivo por faixa, você escolhe quais) ou **Mixagem atual** (um arquivo com o que você está ouvindo).
- **WAV** e **FLAC** em 24 bits, **MP3** em 320 kbps. Se você mudou o tom ou a velocidade, dá para aplicar a mudança no arquivo.
- Arraste o pegador **⋮⋮** de uma trilha para soltar a faixa direto no Reaper, FL Studio, Ableton ou numa pasta.

**Modo palco**

<p align="center"><img src="docs/pc-palco.jpg" alt="Modo palco em tela cheia"></p>

Tela cheia para usar ao vivo, com:
- o nome da música bem grande;
- o BPM (já ajustado pela velocidade) e o tempo restante;
- uma luz que pisca no tempo, mais forte na primeira batida de cada compasso, e os números da contagem;
- a próxima música da setlist.

As setas trocam de música e Esc sai.

**Sempre por perto:** o Ensaia abre junto com o Windows, minimizado como ícone perto do relógio. Fechar a janela só esconde o app: ele continua separando músicas e atendendo o celular. Para fechar de vez, use **Sair** no ícone.

**Atalhos de teclado**

| Tecla | O que faz |
|---|---|
| Espaço | Tocar / pausar |
| ← / → | Voltar / avançar 5 segundos |
| Home | Voltar ao começo |
| 1 a 7 | Mutar a faixa correspondente |
| M | Ligar / desligar o metrônomo |
| L | Repetir 4 compassos / tirar o loop |
| ↑ / ↓ | Volume geral |
| PgUp / PgDn | Música anterior / próxima da setlist |
| P | Modo palco (Esc sai) |
| Ctrl+E | Exportar |

## App do Android

<p align="center"><img src="docs/celular-player.png" width="280" alt="Player do Ensaia no celular"></p>

- Mesa de som com faders, medidores de nível, **M** e **S** por faixa. Com mais de 4 faixas, a mesa rola para o lado.
- Metrônomo inteligente, contagem, velocidade, tom, loop e exportação em WAV.
- Biblioteca, setlists com arrastar para reordenar, fila e busca no YouTube Music.
- **Separa no próprio celular**, mesmo sem PC por perto. Leva alguns minutos por música, em 4 faixas.
- Em português, inglês e espanhol, seguindo o idioma do celular (dá para trocar em Configurações).

## Como o PC e o celular conversam

Com os dois no mesmo Wi-Fi e o Ensaia aberto no PC:

1. O celular encontra o PC sozinho. Na primeira vez, toque em **"Conectar ao PC"** no topo da biblioteca: o PC mostra uma janela com um código de 4 dígitos, o mesmo que aparece no celular, e você escolhe **Permitir** ou **Recusar**. Só celulares autorizados sincronizam, e dá para remover qualquer um em Configurações.
2. As músicas do PC aparecem no celular com **"No computador · toque para baixar"**. Você baixa só as que quiser. Numa setlist, um botão baixa todas de uma vez, útil antes de um show.
3. **Setlists** e **configurações de cada música** ficam iguais nos dois. Se você mudar nos dois aparelhos, vale a alteração mais recente.
4. No modo **Computador** (Configurações do celular), as músicas que você adiciona no celular vão para a fila do PC, que separa em 7 faixas e devolve.

## Como funciona a separação

| Onde | Modelos | Faixas |
|---|---|---|
| PC (placa NVIDIA) | BS-Roformer separa a voz → Mel-Roformer divide a voz em principal e backing → HT-Demucs 6 separa os instrumentos | 7, em FLAC 24 bits |
| Celular | HT-Demucs em ONNX, rodando no processador do celular | 4 |

Numa RTX 3060, uma música de 3 a 5 minutos leva de 1 a 2 minutos. O BPM e as batidas são detectados a partir das próprias faixas, principalmente da bateria e do baixo.

## Instalar

Baixe a última versão na página de [Releases](https://github.com/littlerogger/ensaia/releases/latest).

**Windows**

Precisa de Windows 10 ou 11 de 64 bits e uns 6 GB livres. Placa de vídeo NVIDIA é recomendada, mas não obrigatória: sem ela a separação usa o processador e fica bem mais lenta.

1. Baixe o `Ensaia-Setup-x.y.z.exe` e abra.
2. O Windows deve mostrar o aviso azul **"O Windows protegeu o computador"**, porque o instalador não tem uma assinatura digital paga. Clique em **Mais informações** e depois em **Executar assim mesmo**.
3. O Ensaia instala só para o seu usuário, sem pedir administrador. Para desinstalar, use Configurações > Apps do Windows.
4. Na primeira separação, o app baixa o motor (Python e bibliotecas, cerca de 3 GB) e os modelos (1,6 GB). O progresso aparece na fila.

**Android**

Precisa de Android 8 ou mais novo, com processador de 64 bits.

1. No celular, baixe o `Ensaia-Android-x.y.z.apk` e abra o arquivo.
2. Se o Android pedir, permita que o navegador ou o app de arquivos **instale apps desconhecidos**.
3. Para atualizar, instale a versão nova por cima. As músicas continuam no celular.

**Atualizações:** ao abrir, o app confere no GitHub se há uma versão nova e mostra um aviso com o link para baixar.

## Compilar

Requisitos: JDK 21, Android SDK (API 36), [uv](https://github.com/astral-sh/uv) e [Inno Setup 6](https://jrsoftware.org/isinfo.php) para o instalador do Windows, e Python 3.14 com uma placa NVIDIA para desenvolver o motor do PC.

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

O Ensaia está em fase de teste, então cada relato ajuda.

1. No app, abra **Configurações > Sobre e suporte** e toque em **Copiar informações para suporte**. Isso copia a versão, o aparelho e os últimos erros do app, sem músicas nem dados pessoais.
2. Toque em **Relatar um problema** (ou abra as [Issues](https://github.com/littlerogger/ensaia/issues/new/choose)), conte o que aconteceu e cole as informações. Precisa de uma conta gratuita no GitHub; se você não tiver, mande o relato para quem te passou o app.

No PC, o registro de erros fica em `%USERPROFILE%\Ensaia\ensaia.log`.

## Perguntas frequentes

**Preciso de placa de vídeo?** Não. Com uma placa NVIDIA, o PC separa uma música em 1 a 2 minutos; sem ela, usa o processador e demora bem mais. O celular separa sozinho, mais devagar e em 4 faixas.

**Funciona com interface de áudio?** Funciona. Escolha a saída em Configurações. O Ensaia usa o som normal do Windows (não o ASIO), então dá para usar junto com um VST de bateria no ASIO na mesma interface.

**Dá para separar guitarra base e guitarra solo?** Ainda não. Não há um modelo aberto confiável para isso. A guitarra sai numa faixa só.

**Minhas músicas vão para algum servidor?** Não. A separação acontece no seu PC ou no seu celular, e a sincronização é direta entre os dois, pela sua rede.

## Avisos

- O Ensaia é uma ferramenta de **estudo musical**. Respeite os direitos das músicas e os termos de uso dos serviços de onde elas vêm.
- O servidor de sincronização funciona só na rede local e **só atende celulares que você autorizou**. Arquivos enviados pelo celular têm limite de 300 MB.
- Ao abrir, o app consulta o GitHub para saber se há versão nova. Nenhum dado seu é enviado nessa consulta.

## Licença

[GPL-3.0](LICENSE). O Ensaia usa, entre outros, [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPL-3.0), [audio-separator](https://github.com/nomadkaraoke/python-audio-separator) (MIT), [Demucs](https://github.com/facebookresearch/demucs) (MIT), [ONNX Runtime](https://github.com/microsoft/onnxruntime) (MIT), [PyTorch](https://github.com/pytorch/pytorch) (BSD) e [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) (Apache-2.0).
