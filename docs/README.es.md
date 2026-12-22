<p align="center"><img src="icone.png" width="96" alt="Icono de Ensaia"></p>

<h1 align="center">Ensaia</h1>
<p align="center"><b>Separa cualquier canción en pistas y ensaya encima.</b></p>
<p align="center">
<a href="../README.md">Português</a> ·
<a href="README.en.md">English</a> ·
<b>Español</b> ·
<a href="README.fr.md">Français</a> ·
<a href="README.de.md">Deutsch</a> ·
<a href="README.it.md">Italiano</a> ·
<a href="README.ja.md">日本語</a> ·
<a href="README.zh-CN.md">中文</a>
</p>

---

**Ensaia** ("ensaya" en portugués de Brasil) es una app para músicos, para Android y Windows. Toma cualquier canción y separa cada instrumento en su propia pista: voz, batería, bajo, guitarra, teclado. Silencia tu instrumento y toca encima del resto, como si estuvieras con la banda.

Todo funciona en tus propios dispositivos. Sin suscripción, sin cuenta, y tu música nunca se sube a servidores de terceros.

<p align="center"><a href="https://github.com/littlerogger/ensaia/releases/latest"><b>⬇️ Descargar para Windows y Android</b></a></p>

> **Versión de prueba.** Un grupo pequeño de músicos está probando Ensaia. Si algo sale mal, [cuéntanoslo aquí](https://github.com/littlerogger/ensaia/issues/new/choose). La app está en portugués, inglés y español.

<p align="center"><img src="pc-player.jpg" alt="Reproductor de Ensaia en Windows con 6 pistas separadas"></p>

## Lo más destacado

- 🎚️ **7 pistas en el PC:** voz principal, coros, batería, bajo, guitarra, piano/teclado y otros. En el móvil, sin PC, son 4.
- 🎸 **Modo para tu instrumento:** cantante, baterista, bajista, guitarrista o tecladista. Cada canción se abre sin tu parte.
- 🥁 **Metrónomo inteligente:** detecta el BPM y los pulsos de la propia canción y marca el tiempo, con cuenta de 4 u 8 antes de empezar.
- 🐢 **Velocidad y tono independientes:** baja la velocidad de un solo sin cambiar el tono, o cambia el tono sin cambiar la velocidad.
- 🔁 **Bucle de fragmentos** para repetir la misma parte las veces que necesites.
- 📋 **Setlists y modo escenario:** arma el repertorio del concierto y tócalo en orden, con una pantalla completa pensada para el directo.
- 💾 **Cada canción recuerda cómo la dejaste:** volúmenes, silencios, metrónomo, tono, velocidad y bucle.
- 🔎 **Búsqueda en YouTube Music**, incluso álbumes completos (el álbum se convierte en un setlist).
- 🔄 **PC y móvil sincronizados** por el Wi-Fi de casa.
- 📤 **Exporta** en WAV, FLAC o MP3, o arrastra una pista directamente a tu DAW.

## App de Windows

La app del PC parece un estudio: una pista por instrumento con la forma de onda en color, y una regla de compases construida a partir de los pulsos detectados.

**Reproductor estilo DAW**
- Cada pista tiene volumen, **M** (silencio), **S** (solo), **panorama** y medidor de nivel.
- Haz clic en la forma de onda o en la regla para saltar a ese punto. Arrastra sobre la regla para marcar un bucle.
- La barra inferior tiene reproducir, canción anterior y siguiente, bucle, metrónomo, tono, velocidad y volumen general.
- Elige la salida de audio en Configuración, con un botón **Probar** que suena un pitido en ella.

**Biblioteca, búsqueda y cola**

<p align="center"><img src="pc-biblioteca.jpg" alt="Biblioteca de Ensaia en Windows"></p>

- **Biblioteca** en lista, con BPM, número de pistas, duración y filtro.
- **Busca** Canciones, Álbumes o Vídeos. Un clic descarga y separa la canción.
- **Añade un archivo** del ordenador: MP3, M4A, WAV, FLAC, OGG, MP4 y más.
- **Cola** con el progreso de cada separación. Las canciones se separan de una en una, en la tarjeta gráfica (NVIDIA, o AMD/Intel en calidad Turbo) o en el procesador.

**Exportar**

<p align="center"><img src="pc-exportar.jpg" width="420" alt="Ventana de exportación"></p>

- **Pistas separadas** (un archivo por pista, tú eliges cuáles) o **Mezcla actual** (un archivo con lo que estás escuchando).
- **WAV** y **FLAC** a 24 bits, **MP3** a 320 kbps. Si cambiaste el tono o la velocidad, puedes aplicarlo al archivo.
- Arrastra el asa **⋮⋮** de una pista para soltarla directamente en Reaper, FL Studio, Ableton o una carpeta.

**Modo escenario**

<p align="center"><img src="pc-palco.jpg" alt="Modo escenario a pantalla completa"></p>

Pantalla completa para tocar en directo, con:
- el título de la canción en grande;
- el BPM (ajustado a la velocidad) y el tiempo restante;
- una luz que parpadea en cada pulso, más fuerte en el primero de cada compás, y los números de la cuenta;
- la setlist entera al lado, con la canción actual destacada.

Las flechas cambian de canción y Esc sale.

**Siempre a mano:** Ensaia se abre con Windows, minimizado como icono junto al reloj. Cerrar la ventana solo la oculta: la app sigue separando canciones y atendiendo al móvil. Para cerrarla del todo, usa **Sair** (Salir) en el icono.

**Atajos de teclado**

| Tecla | Acción |
|---|---|
| Espacio | Reproducir / pausar |
| ← / → | Retroceder / avanzar 5 segundos |
| Inicio | Volver al principio |
| 1 a 7 | Silenciar esa pista |
| M | Activar / desactivar el metrónomo |
| L | Bucle de 4 compases / quitar el bucle |
| ↑ / ↓ | Volumen general |
| RePág / AvPág | Canción anterior / siguiente del setlist |
| P | Modo escenario (Esc sale) |
| Ctrl+E | Exportar |

## App de Android

<p align="center">
  <img src="celular-player.png" width="250" alt="Reproductor de Ensaia en el móvil">
  <img src="celular-palco.png" width="250" alt="Modo escenario en el móvil">
  <img src="celular-biblioteca.png" width="250" alt="Biblioteca en el móvil">
</p>

- Mesa de mezclas con faders, medidores de nivel, **M** y **S** por pista. Con más de 4 pistas, la mesa se desplaza hacia el lado.
- Metrónomo inteligente, cuenta, velocidad, tono, bucle y exportación en WAV.
- Biblioteca, setlists con arrastrar para reordenar, cola y búsqueda en YouTube Music.
- **Separa en el propio móvil**, incluso sin PC cerca. Tarda unos minutos por canción, en 4 pistas.
- En portugués, inglés y español, según el idioma del móvil (se puede cambiar en Configuración).

## Cómo se comunican el PC y el móvil

Con los dos en el mismo Wi-Fi y Ensaia abierto en el PC:

1. El móvil encuentra el PC solo. La primera vez, toca **"Conectar al PC"** arriba en la biblioteca: el PC muestra una ventana con un código de 4 dígitos, el mismo que aparece en el móvil, y eliges **Permitir** o **Rechazar**. Solo los móviles autorizados sincronizan, y puedes quitar cualquiera en Configuración.
2. Las canciones del PC aparecen en el móvil como **"En el ordenador · toca para descargar"**. Descarga solo las que quieras. En un setlist, un botón las descarga todas, útil antes de un concierto.
3. Los **setlists** y la **configuración de cada canción** quedan iguales en los dos. Si cambias algo en ambos dispositivos, gana el cambio más reciente.
4. En el modo **Ordenador** (Configuración del móvil), las canciones que añades en el móvil van a la cola del PC, que las separa en 7 pistas y las devuelve.

## Cómo funciona la separación

| Dónde | Modelos | Pistas |
|---|---|---|
| PC (GPU NVIDIA) | BS-Roformer separa la voz → Mel-Roformer divide voz principal y coros → HT-Demucs 6 separa los instrumentos | 7, en FLAC de 16 bits |
| Móvil | HT-Demucs en ONNX, en el procesador del móvil | 4 |

En una RTX 3060, una canción de 3 a 5 minutos tarda de 1 a 2 minutos. El BPM y los pulsos se detectan a partir de las propias pistas, sobre todo batería y bajo.

La calidad **Turbo** tarda unos 12 segundos con una canción de 4 minutos, en 6 pistas y con un poco más de sonido filtrándose entre ellas. Sin tarjeta NVIDIA es la opción predeterminada: Ensaia prueba la tarjeta gráfica del PC (AMD, Intel u otra, por DirectX 12) y la usa si es más rápida; si no, usa el procesador, en unos 3 minutos (medido en un Ryzen 5 5600X). El uso de tarjetas AMD e Intel es nuevo y aún no se ha probado en una de ellas.

## Instalar

Descarga la última versión en la página de [Releases](https://github.com/littlerogger/ensaia/releases/latest).

**Windows**

Necesita Windows 10 u 11 de 64 bits y unos 6 GB libres. Se recomienda una tarjeta gráfica NVIDIA, pero no es obligatoria: sin ella, la calidad Turbo tarda unos 3 minutos por canción en un Ryzen 5 5600X.

1. Descarga `Ensaia-Setup-x.y.z.exe` y ábrelo.
2. Es probable que Windows muestre el aviso azul **"Windows protegió su PC"**, porque el instalador no tiene una firma digital de pago. Haz clic en **Más información** y luego en **Ejecutar de todas formas**.
3. Ensaia se instala solo para tu usuario, sin pedir permisos de administrador. Para desinstalarlo, usa Configuración > Aplicaciones de Windows.
4. En la primera separación, la app descarga el motor (Python y bibliotecas, unos 3 GB) y los modelos (1,6 GB). El progreso aparece en la cola.

**Android**

Necesita Android 8 o superior con procesador de 64 bits.

1. En el móvil, descarga `Ensaia-Android-x.y.z.apk` y abre el archivo.
2. Si Android lo pide, permite que el navegador o el gestor de archivos **instale apps desconocidas**.
3. Para actualizar, instala la versión nueva encima de la anterior. Tus canciones siguen en el móvil.

**Actualizaciones:** al abrirse, la app consulta GitHub para ver si hay una versión nueva y muestra un aviso con el enlace de descarga.

## Compilar

Requisitos: JDK 21, Android SDK (API 36), [uv](https://github.com/astral-sh/uv) e [Inno Setup 6](https://jrsoftware.org/isinfo.php) para el instalador de Windows, y Python 3.14 con una GPU NVIDIA para trabajar en el motor del PC.

| Carpeta | Qué es |
|---|---|
| `android/` | App Android (Kotlin, Jetpack Compose, ONNX Runtime) |
| `desktop/` | App de Windows (Kotlin, Compose for Desktop) y el servidor de sincronización |
| `engine/` | Motor de separación y conversor de exportación (Python, PyTorch, audio-separator) |
| `cloud/` | Experimento en pausa para separar en la nube |

**Android**
1. Descarga el modelo HT-Demucs en ONNX (`htdemucs_fp16weights.onnx`, licencia MIT) y guárdalo como `android/app/src/main/assets/htdemucs.onnx`.
2. `cd android && ./gradlew assembleDebug`

**Motor del PC:** la app instalada descarga el motor sola. Para desarrollar, crea el entorno con los comandos al principio de [`engine/requirements.txt`](../engine/requirements.txt) en `.tools/pyenv-sep`; la app ejecutada desde el proyecto usa ese entorno y los modelos en `.tools/sep-models`.

**App de Windows**
1. Pon `uv.exe` en `.tools/uv/` e Inno Setup en `.tools/innosetup/` (el JDK va en `.tools/jdk-21.0.13+9`).
2. Ejecuta `desktop/Gerar instalador.ps1 -Version x.y.z`. Genera la app y el instalador en `desktop/build/installer/`; con `-Install` también lo instala en este PC.
3. Después de cambiar textos de la app, ejecuta `python desktop/check-strings.py` para comprobar que todo esté traducido.

## ¿Encontraste un problema?

Ensaia todavía está en pruebas, así que cada reporte ayuda.

1. En la app, abre **Configuración > Acerca de y soporte** y toca **Copiar información para soporte**. Copia la versión, el dispositivo y los últimos errores de la app, sin canciones ni datos personales.
2. Toca **Reportar un problema** (o abre las [Issues](https://github.com/littlerogger/ensaia/issues/new/choose)), cuenta lo que pasó y pega la información. Necesitas una cuenta gratuita de GitHub; si no tienes, envía el reporte a quien te pasó la app.

En el PC, el registro de errores está en `%USERPROFILE%\Ensaia\ensaia.log`.

## Preguntas frecuentes

**¿Necesito tarjeta gráfica?** No. Con una tarjeta NVIDIA, el PC separa una canción en 1 a 2 minutos, o unos 12 segundos en Turbo; sin ella, Turbo tarda unos 3 minutos en el procesador. El móvil separa por sí solo, más despacio y en 4 pistas.

**¿Funciona con interfaz de audio?** Sí. Elige la salida en Configuración. Ensaia usa el audio normal de Windows (no ASIO).

**¿Puede separar guitarra rítmica y solista?** Todavía no. No hay un modelo abierto fiable para eso, así que la guitarra sale en una sola pista.

**¿Mi música va a algún servidor?** No. La separación ocurre en tu PC o en tu móvil, y la sincronización va directa entre los dos por tu red.

## Avisos

- Ensaia es una herramienta de **estudio musical**. Respeta los derechos de las canciones y los términos de los servicios de donde vienen.
- El servidor de sincronización solo funciona en tu red local y **solo atiende a los móviles que autorizaste**. Los archivos enviados desde el móvil tienen un límite de 300 MB.
- Al abrirse, la app consulta GitHub para saber si hay una versión nueva. No se envía ningún dato tuyo.

## Licencia

[GPL-3.0](../LICENSE). Ensaia usa, entre otros, [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPL-3.0), [audio-separator](https://github.com/nomadkaraoke/python-audio-separator) (MIT), [Demucs](https://github.com/facebookresearch/demucs) (MIT), [ONNX Runtime](https://github.com/microsoft/onnxruntime) (MIT), [PyTorch](https://github.com/pytorch/pytorch) (BSD) y [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) (Apache-2.0), [IBM Plex Sans](https://github.com/IBM/plex) (OFL-1.1).
