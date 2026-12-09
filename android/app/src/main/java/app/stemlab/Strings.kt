package app.stemlab

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** The app's languages. Portuguese is the source: texts are written in Portuguese in the code. */
enum class Lang(val code: String, val label: String) {
    PT("pt", "Português"),
    EN("en", "English"),
    ES("es", "Español"),
}

object I18n {
    /** The phone's language, used when the user did not pick one. */
    val system: Lang
        get() = when (Locale.getDefault().language) {
            "pt" -> Lang.PT
            "es" -> Lang.ES
            else -> Lang.EN
        }

    /** The language picked in Settings; null follows the phone. */
    var chosen: Lang? by mutableStateOf(null)
        private set

    /** Read by [tr], so screens redraw in the new language as soon as it changes. */
    var lang by mutableStateOf(system)
        private set

    private var loaded = false

    /** Loads the saved choice. Called by the activity and the separation service before showing text. */
    fun init(ctx: Context) {
        if (loaded) return
        loaded = true
        chosen = Lang.entries.firstOrNull { it.code == prefs(ctx).getString("language", null) }
        lang = chosen ?: system
    }

    fun choose(ctx: Context, l: Lang?) {
        prefs(ctx).edit().apply { if (l == null) remove("language") else putString("language", l.code) }.apply()
        chosen = l
        lang = l ?: system
    }

    val locale: Locale
        get() = when (lang) {
            Lang.PT -> Locale("pt", "BR")
            Lang.EN -> Locale.ENGLISH
            Lang.ES -> Locale("es")
        }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
}

/**
 * Translates a Portuguese text to the current language. [args] fill `%s` / `%d` in it.
 * Every text passed here must be in [EN] and [ES]: `desktop/check-strings.py android` checks that.
 */
fun tr(pt: String, vararg args: Any?): String {
    val text = when (I18n.lang) {
        Lang.PT -> pt
        Lang.EN -> EN[pt] ?: pt
        Lang.ES -> ES[pt] ?: pt
    }
    return if (args.isEmpty()) text else String.format(I18n.locale, text, *args)
}

/** Marks a Portuguese text that is translated later (with [tr]) where it is shown, e.g. enum labels. */
fun tk(pt: String): String = pt

// Text pairs: Portuguese (as written in the code) to the translation.
private val EN = mapOf(
    // Stems and play modes
    "Vocais" to "Vocals",
    "Bateria" to "Drums",
    "Baixo" to "Bass",
    "Guitarra" to "Guitar",
    "Teclado" to "Keys",
    "Outros" to "Other",
    "Padrão" to "Default",
    "Cada música abre como você a deixou." to "Each song opens the way you left it.",
    "Cantor" to "Singer",
    "Abre sem a voz principal." to "Opens without the lead vocal.",
    "Baterista" to "Drummer",
    "Abre sem a bateria." to "Opens without the drums.",
    "Baixista" to "Bassist",
    "Abre sem o baixo." to "Opens without the bass.",
    "Guitarrista" to "Guitarist",
    "Abre sem a guitarra (base e solo juntas)." to "Opens without the guitar (rhythm and lead together).",
    "Tecladista" to "Keyboardist",
    "Abre sem o piano e o teclado." to "Opens without the piano and keys.",
    // Audio and errors
    "O arquivo não contém áudio" to "The file has no audio",
    "Não foi possível decodificar o áudio" to "Could not decode the audio",
    "Música curta demais para detectar batidas" to "Song too short to detect beats",
    "Sem batidas detectáveis" to "No detectable beats",
    "Música" to "Song",
    "musica" to "song",
    "Processamento interrompido" to "Processing interrupted",
    "Não foi possível abrir: %s" to "Could not open: %s",
    "Erro: %s" to "Error: %s",
    "desconhecido" to "unknown",
    "Erro desconhecido" to "Unknown error",
    "Falha ao importar: %s" to "Import failed: %s",
    "Falha ao exportar: %s" to "Export failed: %s",
    "O computador respondeu HTTP %d" to "The computer answered HTTP %d",
    "Erro no computador: %s" to "Error on the computer: %s",
    "Falha ao baixar a faixa %s (HTTP %d)" to "Could not download the %s track (HTTP %d)",
    "Faixa %s incompleta" to "Track %s incomplete",
    "Falha ao baixar %s (HTTP %d)" to "Could not download %s (HTTP %d)",
    "Falha ao baixar \"%s\": %s" to "Could not download \"%s\": %s",
    "Computador não encontrado no Wi-Fi" to "Computer not found on the Wi-Fi",
    "Este celular não está autorizado no computador" to "This phone is not allowed on the computer",
    "Nenhuma faixa de áudio disponível para este vídeo" to "No audio track available for this video",
    "Falha no download (HTTP %d)" to "Download failed (HTTP %d)",
    "Tamanho do áudio desconhecido" to "Unknown audio size",
    "Download interrompido" to "Download interrupted",
    // Navigation and library
    "Fila (%d)" to "Queue (%d)",
    "Fila" to "Queue",
    "%d de %d" to "%d of %d",
    " · próxima: %s" to " · next: %s",
    " · última" to " · last",
    "Tocando agora" to "Now playing",
    "Continuar tocando" to "Keep playing",
    "Tocar" to "Play",
    "Próxima" to "Next",
    "Conectar ao %s" to "Connect to %s",
    "PC desconectado" to "PC disconnected",
    "Filtrar" to "Filter",
    "Configurações" to "Settings",
    "Filtrar biblioteca" to "Filter library",
    "Adicionar" to "Add",
    "Todas (%d)" to "All (%d)",
    "Nome" to "Name",
    "Data" to "Date",
    "Nenhuma música ainda.\nBusque no YouTube ou adicione um arquivo para separar em vocais, bateria, baixo e guitarra." to
        "No songs yet.\nSearch YouTube or add a file to split it into vocals, drums, bass and guitar.",
    "Arquivo do aparelho" to "File on this device",
    "No computador · %d faixas · %d MB · toque para baixar" to "On the computer · %d tracks · %d MB · tap to download",
    "No PC: %s · %d%%" to "On the PC: %s · %d%%",
    "Na fila do computador" to "In the computer's queue",
    "Na fila" to "Queued",
    "Baixar do computador" to "Download from the computer",
    "Opções" to "Options",
    "Tentar novamente" to "Try again",
    "Adicionar à setlist" to "Add to setlist",
    "Remover do celular" to "Remove from phone",
    "Excluir da biblioteca" to "Delete from library",
    "Excluir \"%s\"?" to "Delete \"%s\"?",
    "As faixas baixadas saem do celular. A música continua no computador e pode ser baixada de novo." to
        "The downloaded tracks leave the phone. The song stays on the computer and can be downloaded again.",
    "A música e suas faixas separadas serão apagadas do aparelho." to "The song and its separated tracks will be deleted from this device.",
    "Excluir" to "Delete",
    "Cancelar" to "Cancel",
    "Fechar" to "Close",
    "Adicione uma música" to "Add a song",
    "Arquivos do aparelho" to "Files on this device",
    "Músicas do app Arquivos, Google Drive e outros." to "Songs from the Files app, Google Drive and others.",
    "Busque uma música, baixe o áudio e separe as faixas." to "Search for a song, download the audio and split the tracks.",
    "Formatos compatíveis" to "Supported formats",
    // Player
    "Minimizar" to "Minimize",
    "Exportar" to "Export",
    "Voltar 10 s" to "Back 10 s",
    "Avançar 10 s" to "Forward 10 s",
    "Tom" to "Key",
    "Repetir trecho" to "Loop section",
    "Voltar ao original" to "Back to original",
    "Exportado" to "Exported",
    "Opções da música" to "Song options",
    "Metrônomo e velocidade" to "Metronome and speed",
    "Tom da Música" to "Song key",
    "Metrônomo Inteligente" to "Smart metronome",
    "Velocidade" to "Speed",
    "Clique nas batidas · %.0f BPM detectado" to "Click on the beats · %.0f BPM detected",
    "Analisando batidas…" to "Analyzing beats…",
    "Não foi possível detectar as batidas" to "Could not detect the beats",
    "Volume" to "Volume",
    "Subdivisão" to "Subdivision",
    "Contagem antes de tocar (batidas)" to "Count-in before playing (beats)",
    "Contagem antes de tocar: precisa das batidas detectadas" to "Count-in before playing: needs the detected beats",
    "Não" to "Off",
    "semitons" to "semitones",
    "Marcar A" to "Set A",
    "Marcar B" to "Set B",
    "Toque em A no início e em B no fim do trecho enquanto a música toca." to
        "Tap A at the start and B at the end of the section while the song plays.",
    "Limpar repetição" to "Clear loop",
    "Mixagem atual" to "Current mix",
    "Aplicar tom e velocidade" to "Apply key and speed",
    "Salvar WAV" to "Save WAV",
    "Diminuir" to "Decrease",
    "Aumentar" to "Increase",
    // Pairing
    "Conectar ao computador" to "Connect to the computer",
    "No computador, confira se aparece o mesmo código e toque em Permitir." to
        "On the computer, check that the same code appears and click Allow.",
    "Pronto! Este celular agora sincroniza com o computador." to "Done! This phone now syncs with the computer.",
    "O computador recusou a conexão." to "The computer refused the connection.",
    "O tempo acabou. Toque no nome do computador para tentar de novo." to "Time ran out. Tap the computer's name to try again.",
    "Não foi possível falar com o computador." to "Could not reach the computer.",
    // Queue and separation
    "Separação no computador %s" to "Separation on the computer %s",
    "Separação no celular" to "Separation on the phone",
    "Nada na fila. As músicas que você baixar aparecem aqui enquanto são separadas." to
        "Nothing in the queue. Songs you download show up here while they are separated.",
    "Em andamento" to "In progress",
    "Iniciando" to "Starting",
    "Aguardando (%d)" to "Waiting (%d)",
    "Com erro (%d)" to "Failed (%d)",
    "Remover" to "Remove",
    "Enviando ao computador" to "Sending to the computer",
    "Separando no computador" to "Separating on the computer",
    "Recebendo faixas" to "Receiving tracks",
    "Separação de faixas" to "Track separation",
    "Preparando…" to "Preparing…",
    "Baixando do computador" to "Downloading from the computer",
    "Computador não encontrado. Separando no celular." to "Computer not found. Separating on the phone.",
    "Baixando" to "Downloading",
    "Lendo áudio" to "Reading audio",
    "Carregando modelo" to "Loading model",
    "Separando" to "Separating",
    "Analisando batidas" to "Analyzing beats",
    "Preparando faixas" to "Preparing tracks",
    // Search
    "Nada encontrado." to "Nothing found.",
    "Falha na busca: %s" to "Search failed: %s",
    "Voltar" to "Back",
    "Buscar" to "Search",
    "Buscar no YouTube" to "Search YouTube",
    "Buscar no YouTube Music" to "Search YouTube Music",
    "Músicas" to "Songs",
    "Álbuns" to "Albums",
    "Vídeos" to "Videos",
    "Digite o nome da música, do álbum ou do artista. \"Músicas\" e \"Álbuns\" buscam as gravações de estúdio do YouTube Music; \"Vídeos\" busca clipes e outros vídeos." to
        "Type the name of the song, album or artist. \"Songs\" and \"Albums\" search the studio recordings on YouTube Music; \"Videos\" searches music videos and other videos.",
    "Álbum" to "Album",
    "Adicionada à fila" to "Added to the queue",
    "Na biblioteca" to "In the library",
    "Baixar e separar" to "Download and separate",
    "Este álbum não tem faixas disponíveis." to "This album has no available tracks.",
    "Falha ao abrir o álbum: %s" to "Could not open the album: %s",
    "%d faixas · %d min" to "%d tracks · %d min",
    "%d faixas na fila. Setlist \"%s\" criada." to "%d tracks queued. Setlist \"%s\" created.",
    "Carregando faixas…" to "Loading tracks…",
    "Nada para baixar" to "Nothing to download",
    "Baixar álbum" to "Download album",
    "Baixar %d faixas" to "Download %d tracks",
    "Já está na biblioteca" to "Already in the library",
    "Marcada" to "Checked",
    "Desmarcada" to "Unchecked",
    // Setlists
    "Nova setlist" to "New setlist",
    "Crie setlists para organizar suas músicas em pastas, na ordem que quiser." to
        "Create setlists to organize your songs in folders, in any order you like.",
    "Renomear setlist" to "Rename setlist",
    "Renomear" to "Rename",
    "Excluir setlist" to "Delete setlist",
    "As músicas continuam na biblioteca." to "The songs stay in the library.",
    "1 música" to "1 song",
    "%d músicas" to "%d songs",
    "Tocar em ordem" to "Play in order",
    "Baixar todas do computador" to "Download all from the computer",
    "Adicionar músicas" to "Add songs",
    "Esta setlist está vazia. Toque em + para adicionar músicas." to "This setlist is empty. Tap + to add songs.",
    "Tocando" to "Playing",
    "No computador · toque para baixar" to "On the computer · tap to download",
    "Baixando do computador…" to "Downloading from the computer…",
    "Separando no computador…" to "Separating on the computer…",
    "Ainda processando" to "Still processing",
    "Remover da setlist" to "Remove from setlist",
    "Arrastar para reordenar" to "Drag to reorder",
    "Adicionar a \"%s\"" to "Add to \"%s\"",
    "Sua biblioteca está vazia." to "Your library is empty.",
    "Na setlist" to "In the setlist",
    "Nome da setlist" to "Setlist name",
    "Salvar" to "Save",
    // Settings
    "Ao abrir uma música" to "When opening a song",
    "Tocar automaticamente" to "Play automatically",
    "A música começa assim que abre." to "The song starts as soon as it opens.",
    "Começar pausada" to "Start paused",
    "A música abre parada e você dá o play." to "The song opens stopped and you press play.",
    "Modo: o que você toca" to "Mode: what you play",
    "Onde separar as faixas" to "Where to separate the tracks",
    "Celular" to "Phone",
    "Funciona em qualquer lugar. Mais lento." to "Works anywhere. Slower.",
    "Computador" to "Computer",
    "O Ensaia do PC separa em 7 faixas, bem mais rápido. A música chega aqui sozinha quando termina. Precisa do PC ligado no mesmo Wi-Fi." to
        "Ensaia on the PC separates into 7 tracks, much faster. The song arrives here on its own when it is done. Needs the PC on, on the same Wi-Fi.",
    "Computadores na rede" to "Computers on the network",
    "Nenhum computador encontrado. Abra o Ensaia no PC e confira se o celular está no mesmo Wi-Fi." to
        "No computer found. Open Ensaia on the PC and check that the phone is on the same Wi-Fi.",
    "Procurando…" to "Searching…",
    "Disponível · %s" to "Available · %s",
    "Sem resposta · %s" to "Not answering · %s",
    "Selecionado" to "Selected",
    "Toque no computador que deve fazer a separação." to "Tap the computer that should do the separation.",
    "Se o computador não responder na hora de separar, o app avisa e faz a separação no celular. As músicas e setlists do PC aparecem na biblioteca mesmo no modo Celular." to
        "If the computer does not answer when it is time to separate, the app tells you and separates on the phone. The PC's songs and setlists show up in the library even in Phone mode.",
    "Idioma" to "Language",
    "Automático (%s)" to "Automatic (%s)",
    "Nova versão disponível: %s" to "New version available: %s",
    "Baixar" to "Download",
    "Agora não" to "Not now",
    "Sobre e suporte" to "About and support",
    "Ensaia %s · versão de teste" to "Ensaia %s · test version",
    "Achou um problema? Copie as informações para suporte e cole no relato. Elas trazem a versão, o celular e os últimos erros do app, sem nenhuma música nem dado pessoal." to "Found a problem? Copy the support info and paste it into your report. It has the version, the phone and the app's latest errors, with no songs or personal data.",
    "Copiado" to "Copied",
    "Copiar informações para suporte" to "Copy support info",
    "Relatar um problema" to "Report a problem",
    "Baixar a versão %s" to "Download version %s",
    "Vale para todas as músicas: o metrônomo conta antes de a música começar do início. Precisa das batidas detectadas." to "Applies to every song: the metronome counts in before the song starts from the beginning. Needs the detected beats.",
    "Desligada" to "Off",
    "4 tempos" to "4 beats",
    "8 tempos" to "8 beats",
    "Contagem antes de começar" to "Count-in before starting",
)

private val ES = mapOf(
    // Stems and play modes
    "Vocais" to "Voz",
    "Bateria" to "Batería",
    "Baixo" to "Bajo",
    "Guitarra" to "Guitarra",
    "Teclado" to "Teclado",
    "Outros" to "Otros",
    "Padrão" to "Predeterminado",
    "Cada música abre como você a deixou." to "Cada canción se abre como la dejaste.",
    "Cantor" to "Cantante",
    "Abre sem a voz principal." to "Se abre sin la voz principal.",
    "Baterista" to "Baterista",
    "Abre sem a bateria." to "Se abre sin la batería.",
    "Baixista" to "Bajista",
    "Abre sem o baixo." to "Se abre sin el bajo.",
    "Guitarrista" to "Guitarrista",
    "Abre sem a guitarra (base e solo juntas)." to "Se abre sin la guitarra (rítmica y solista juntas).",
    "Tecladista" to "Tecladista",
    "Abre sem o piano e o teclado." to "Se abre sin el piano y el teclado.",
    // Audio and errors
    "O arquivo não contém áudio" to "El archivo no contiene audio",
    "Não foi possível decodificar o áudio" to "No se pudo decodificar el audio",
    "Música curta demais para detectar batidas" to "Canción demasiado corta para detectar los pulsos",
    "Sem batidas detectáveis" to "Sin pulsos detectables",
    "Música" to "Canción",
    "musica" to "cancion",
    "Processamento interrompido" to "Procesamiento interrumpido",
    "Não foi possível abrir: %s" to "No se pudo abrir: %s",
    "Erro: %s" to "Error: %s",
    "desconhecido" to "desconocido",
    "Erro desconhecido" to "Error desconocido",
    "Falha ao importar: %s" to "Error al importar: %s",
    "Falha ao exportar: %s" to "Error al exportar: %s",
    "O computador respondeu HTTP %d" to "La computadora respondió HTTP %d",
    "Erro no computador: %s" to "Error en la computadora: %s",
    "Falha ao baixar a faixa %s (HTTP %d)" to "No se pudo descargar la pista %s (HTTP %d)",
    "Faixa %s incompleta" to "Pista %s incompleta",
    "Falha ao baixar %s (HTTP %d)" to "No se pudo descargar %s (HTTP %d)",
    "Falha ao baixar \"%s\": %s" to "No se pudo descargar \"%s\": %s",
    "Computador não encontrado no Wi-Fi" to "No se encontró la computadora en el Wi-Fi",
    "Este celular não está autorizado no computador" to "Este celular no está autorizado en la computadora",
    "Nenhuma faixa de áudio disponível para este vídeo" to "No hay pista de audio disponible para este video",
    "Falha no download (HTTP %d)" to "Error en la descarga (HTTP %d)",
    "Tamanho do áudio desconhecido" to "Tamaño del audio desconocido",
    "Download interrompido" to "Descarga interrumpida",
    // Navigation and library
    "Fila (%d)" to "Cola (%d)",
    "Fila" to "Cola",
    "%d de %d" to "%d de %d",
    " · próxima: %s" to " · siguiente: %s",
    " · última" to " · última",
    "Tocando agora" to "Reproduciendo ahora",
    "Continuar tocando" to "Seguir reproduciendo",
    "Tocar" to "Reproducir",
    "Próxima" to "Siguiente",
    "Conectar ao %s" to "Conectar a %s",
    "PC desconectado" to "PC desconectada",
    "Filtrar" to "Filtrar",
    "Configurações" to "Configuración",
    "Filtrar biblioteca" to "Filtrar biblioteca",
    "Adicionar" to "Agregar",
    "Todas (%d)" to "Todas (%d)",
    "Nome" to "Nombre",
    "Data" to "Fecha",
    "Nenhuma música ainda.\nBusque no YouTube ou adicione um arquivo para separar em vocais, bateria, baixo e guitarra." to
        "Todavía no hay canciones.\nBusca en YouTube o agrega un archivo para separarlo en voz, batería, bajo y guitarra.",
    "Arquivo do aparelho" to "Archivo del dispositivo",
    "No computador · %d faixas · %d MB · toque para baixar" to "En la computadora · %d pistas · %d MB · toca para descargar",
    "No PC: %s · %d%%" to "En la PC: %s · %d%%",
    "Na fila do computador" to "En la cola de la computadora",
    "Na fila" to "En cola",
    "Baixar do computador" to "Descargar de la computadora",
    "Opções" to "Opciones",
    "Tentar novamente" to "Reintentar",
    "Adicionar à setlist" to "Agregar a setlist",
    "Remover do celular" to "Quitar del celular",
    "Excluir da biblioteca" to "Eliminar de la biblioteca",
    "Excluir \"%s\"?" to "¿Eliminar \"%s\"?",
    "As faixas baixadas saem do celular. A música continua no computador e pode ser baixada de novo." to
        "Las pistas descargadas se quitan del celular. La canción sigue en la computadora y se puede descargar de nuevo.",
    "A música e suas faixas separadas serão apagadas do aparelho." to "La canción y sus pistas separadas se borrarán del dispositivo.",
    "Excluir" to "Eliminar",
    "Cancelar" to "Cancelar",
    "Fechar" to "Cerrar",
    "Adicione uma música" to "Agrega una canción",
    "Arquivos do aparelho" to "Archivos del dispositivo",
    "Músicas do app Arquivos, Google Drive e outros." to "Canciones de la app Archivos, Google Drive y otras.",
    "Busque uma música, baixe o áudio e separe as faixas." to "Busca una canción, descarga el audio y separa las pistas.",
    "Formatos compatíveis" to "Formatos compatibles",
    // Player
    "Minimizar" to "Minimizar",
    "Exportar" to "Exportar",
    "Voltar 10 s" to "Retroceder 10 s",
    "Avançar 10 s" to "Avanzar 10 s",
    "Tom" to "Tono",
    "Repetir trecho" to "Repetir sección",
    "Voltar ao original" to "Volver al original",
    "Exportado" to "Exportado",
    "Opções da música" to "Opciones de la canción",
    "Metrônomo e velocidade" to "Metrónomo y velocidad",
    "Tom da Música" to "Tono de la canción",
    "Metrônomo Inteligente" to "Metrónomo inteligente",
    "Velocidade" to "Velocidad",
    "Clique nas batidas · %.0f BPM detectado" to "Clic en los pulsos · %.0f BPM detectado",
    "Analisando batidas…" to "Analizando pulsos…",
    "Não foi possível detectar as batidas" to "No se pudieron detectar los pulsos",
    "Volume" to "Volumen",
    "Subdivisão" to "Subdivisión",
    "Contagem antes de tocar (batidas)" to "Cuenta antes de tocar (pulsos)",
    "Contagem antes de tocar: precisa das batidas detectadas" to "Cuenta antes de tocar: necesita los pulsos detectados",
    "Não" to "No",
    "semitons" to "semitonos",
    "Marcar A" to "Marcar A",
    "Marcar B" to "Marcar B",
    "Toque em A no início e em B no fim do trecho enquanto a música toca." to
        "Toca A al inicio y B al final de la sección mientras suena la canción.",
    "Limpar repetição" to "Quitar repetición",
    "Mixagem atual" to "Mezcla actual",
    "Aplicar tom e velocidade" to "Aplicar tono y velocidad",
    "Salvar WAV" to "Guardar WAV",
    "Diminuir" to "Disminuir",
    "Aumentar" to "Aumentar",
    // Pairing
    "Conectar ao computador" to "Conectar a la computadora",
    "No computador, confira se aparece o mesmo código e toque em Permitir." to
        "En la computadora, comprueba que aparece el mismo código y haz clic en Permitir.",
    "Pronto! Este celular agora sincroniza com o computador." to "¡Listo! Este celular ahora se sincroniza con la computadora.",
    "O computador recusou a conexão." to "La computadora rechazó la conexión.",
    "O tempo acabou. Toque no nome do computador para tentar de novo." to "Se acabó el tiempo. Toca el nombre de la computadora para intentarlo de nuevo.",
    "Não foi possível falar com o computador." to "No se pudo comunicar con la computadora.",
    // Queue and separation
    "Separação no computador %s" to "Separación en la computadora %s",
    "Separação no celular" to "Separación en el celular",
    "Nada na fila. As músicas que você baixar aparecem aqui enquanto são separadas." to
        "No hay nada en la cola. Las canciones que descargues aparecen aquí mientras se separan.",
    "Em andamento" to "En curso",
    "Iniciando" to "Iniciando",
    "Aguardando (%d)" to "En espera (%d)",
    "Com erro (%d)" to "Con error (%d)",
    "Remover" to "Quitar",
    "Enviando ao computador" to "Enviando a la computadora",
    "Separando no computador" to "Separando en la computadora",
    "Recebendo faixas" to "Recibiendo pistas",
    "Separação de faixas" to "Separación de pistas",
    "Preparando…" to "Preparando…",
    "Baixando do computador" to "Descargando de la computadora",
    "Computador não encontrado. Separando no celular." to "No se encontró la computadora. Separando en el celular.",
    "Baixando" to "Descargando",
    "Lendo áudio" to "Leyendo audio",
    "Carregando modelo" to "Cargando modelo",
    "Separando" to "Separando",
    "Analisando batidas" to "Analizando pulsos",
    "Preparando faixas" to "Preparando pistas",
    // Search
    "Nada encontrado." to "No se encontró nada.",
    "Falha na busca: %s" to "Error en la búsqueda: %s",
    "Voltar" to "Volver",
    "Buscar" to "Buscar",
    "Buscar no YouTube" to "Buscar en YouTube",
    "Buscar no YouTube Music" to "Buscar en YouTube Music",
    "Músicas" to "Canciones",
    "Álbuns" to "Álbumes",
    "Vídeos" to "Videos",
    "Digite o nome da música, do álbum ou do artista. \"Músicas\" e \"Álbuns\" buscam as gravações de estúdio do YouTube Music; \"Vídeos\" busca clipes e outros vídeos." to
        "Escribe el nombre de la canción, del álbum o del artista. \"Canciones\" y \"Álbumes\" buscan las grabaciones de estudio de YouTube Music; \"Videos\" busca videoclips y otros videos.",
    "Álbum" to "Álbum",
    "Adicionada à fila" to "Agregada a la cola",
    "Na biblioteca" to "En la biblioteca",
    "Baixar e separar" to "Descargar y separar",
    "Este álbum não tem faixas disponíveis." to "Este álbum no tiene pistas disponibles.",
    "Falha ao abrir o álbum: %s" to "No se pudo abrir el álbum: %s",
    "%d faixas · %d min" to "%d pistas · %d min",
    "%d faixas na fila. Setlist \"%s\" criada." to "%d pistas en la cola. Setlist \"%s\" creada.",
    "Carregando faixas…" to "Cargando pistas…",
    "Nada para baixar" to "Nada para descargar",
    "Baixar álbum" to "Descargar álbum",
    "Baixar %d faixas" to "Descargar %d pistas",
    "Já está na biblioteca" to "Ya está en la biblioteca",
    "Marcada" to "Marcada",
    "Desmarcada" to "Desmarcada",
    // Setlists
    "Nova setlist" to "Nueva setlist",
    "Crie setlists para organizar suas músicas em pastas, na ordem que quiser." to
        "Crea setlists para organizar tus canciones en carpetas, en el orden que quieras.",
    "Renomear setlist" to "Renombrar setlist",
    "Renomear" to "Renombrar",
    "Excluir setlist" to "Eliminar setlist",
    "As músicas continuam na biblioteca." to "Las canciones siguen en la biblioteca.",
    "1 música" to "1 canción",
    "%d músicas" to "%d canciones",
    "Tocar em ordem" to "Reproducir en orden",
    "Baixar todas do computador" to "Descargar todas de la computadora",
    "Adicionar músicas" to "Agregar canciones",
    "Esta setlist está vazia. Toque em + para adicionar músicas." to "Esta setlist está vacía. Toca + para agregar canciones.",
    "Tocando" to "Sonando",
    "No computador · toque para baixar" to "En la computadora · toca para descargar",
    "Baixando do computador…" to "Descargando de la computadora…",
    "Separando no computador…" to "Separando en la computadora…",
    "Ainda processando" to "Todavía procesando",
    "Remover da setlist" to "Quitar de la setlist",
    "Arrastar para reordenar" to "Arrastrar para reordenar",
    "Adicionar a \"%s\"" to "Agregar a \"%s\"",
    "Sua biblioteca está vazia." to "Tu biblioteca está vacía.",
    "Na setlist" to "En la setlist",
    "Nome da setlist" to "Nombre de la setlist",
    "Salvar" to "Guardar",
    // Settings
    "Ao abrir uma música" to "Al abrir una canción",
    "Tocar automaticamente" to "Reproducir automáticamente",
    "A música começa assim que abre." to "La canción empieza en cuanto se abre.",
    "Começar pausada" to "Empezar en pausa",
    "A música abre parada e você dá o play." to "La canción se abre detenida y tú le das play.",
    "Modo: o que você toca" to "Modo: lo que tocas",
    "Onde separar as faixas" to "Dónde separar las pistas",
    "Celular" to "Celular",
    "Funciona em qualquer lugar. Mais lento." to "Funciona en cualquier lugar. Más lento.",
    "Computador" to "Computadora",
    "O Ensaia do PC separa em 7 faixas, bem mais rápido. A música chega aqui sozinha quando termina. Precisa do PC ligado no mesmo Wi-Fi." to
        "Ensaia en la PC separa en 7 pistas, mucho más rápido. La canción llega aquí sola cuando termina. Necesita la PC encendida en el mismo Wi-Fi.",
    "Computadores na rede" to "Computadoras en la red",
    "Nenhum computador encontrado. Abra o Ensaia no PC e confira se o celular está no mesmo Wi-Fi." to
        "No se encontró ninguna computadora. Abre Ensaia en la PC y comprueba que el celular está en el mismo Wi-Fi.",
    "Procurando…" to "Buscando…",
    "Disponível · %s" to "Disponible · %s",
    "Sem resposta · %s" to "Sin respuesta · %s",
    "Selecionado" to "Seleccionada",
    "Toque no computador que deve fazer a separação." to "Toca la computadora que debe hacer la separación.",
    "Se o computador não responder na hora de separar, o app avisa e faz a separação no celular. As músicas e setlists do PC aparecem na biblioteca mesmo no modo Celular." to
        "Si la computadora no responde al momento de separar, la app avisa y hace la separación en el celular. Las canciones y setlists de la PC aparecen en la biblioteca incluso en modo Celular.",
    "Idioma" to "Idioma",
    "Automático (%s)" to "Automático (%s)",
    "Nova versão disponível: %s" to "Nueva versión disponible: %s",
    "Baixar" to "Descargar",
    "Agora não" to "Ahora no",
    "Sobre e suporte" to "Acerca de y soporte",
    "Ensaia %s · versão de teste" to "Ensaia %s · versión de prueba",
    "Achou um problema? Copie as informações para suporte e cole no relato. Elas trazem a versão, o celular e os últimos erros do app, sem nenhuma música nem dado pessoal." to "¿Encontraste un problema? Copia la información para soporte y pégala en tu reporte. Incluye la versión, el celular y los últimos errores de la app, sin canciones ni datos personales.",
    "Copiado" to "Copiado",
    "Copiar informações para suporte" to "Copiar información para soporte",
    "Relatar um problema" to "Reportar un problema",
    "Baixar a versão %s" to "Descargar la versión %s",
    "Vale para todas as músicas: o metrônomo conta antes de a música começar do início. Precisa das batidas detectadas." to "Vale para todas las canciones: el metrónomo cuenta antes de que la canción empiece desde el inicio. Necesita los pulsos detectados.",
    "Desligada" to "Desactivada",
    "4 tempos" to "4 tiempos",
    "8 tempos" to "8 tiempos",
    "Contagem antes de começar" to "Cuenta antes de empezar",
)
