package app.stemlab

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropTransferAction
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.DragAndDropTransferable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.io.File
import javax.swing.JFileChooser
import kotlin.concurrent.thread

@Composable
fun ExportDialog(song: Song, e: PlayerEngine, onClose: () -> Unit) {
    var mixMode by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(song.stems.indices.toSet()) }
    var format by remember { mutableStateOf(Export.Format.WAV) }
    var fx by remember { mutableStateOf(e.params.needsStretch) }
    var dir by remember { mutableStateOf(Export.defaultDir(song)) }
    var result by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val progress by Export.progress.collectAsState()
    val busy = progress != null
    val can = !busy && (mixMode || picked.isNotEmpty())

    fun run() {
        result = null; error = null
        val stems = if (mixMode) emptyList() else picked.sorted()
        val f = format; val d = dir; val apply = fx
        thread(name = "export") {
            runCatching { Export.run(song, e.params, stems, f, apply, d) }
                .onSuccess { result = if (it.size == 1) tr("Pronto: %s", it[0].name) else tr("Pronto: %d arquivos salvos", it.size) }
                .onFailure { Log.error("Falha ao exportar", it); error = it.message ?: tr("Falha ao exportar") }
        }
    }

    Modal(tr("Exportar"), { if (!busy) onClose() }, width = 720.dp, subtitle = listOf(song.title, song.artist).filter { it.isNotEmpty() }.joinToString(", "), footer = {
        val p = progress
        Column(Modifier.weight(1f)) {
            when {
                p != null -> { Line1(p.first, color = AccentText); Bar(p.second, Modifier.fillMaxWidth().padding(top = 6.dp)) }
                error != null -> Text(error!!, color = Danger, maxLines = 2)
                result != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Ico.check, null, Modifier.size(16.dp), tint = Accent)
                    Spacer(Modifier.width(8.dp))
                    Line1(result!!, color = AccentText)
                }
                else -> {
                    val n = if (mixMode) 1 else picked.size
                    val kind = when (format) {
                        Export.Format.WAV -> tr("24 bits, sem compressão")
                        Export.Format.FLAC -> tr("24 bits, sem perda e menor")
                        Export.Format.MP3 -> tr("320 kbps, para ouvir e mandar")
                    }
                    Line1(if (n == 0) tr("Escolha pelo menos uma faixa") else (if (n == 1) tr("1 arquivo %s", format.label) else tr("%d arquivos %s", n, format.label)) + ", " + kind, color = Muted)
                }
            }
        }
        if (result != null) Btn(tr("Abrir pasta"), { runCatching { java.awt.Desktop.getDesktop().open(dir) } }, icon = Ico.folder)
        Btn(if (result != null) tr("Fechar") else tr("Cancelar"), { if (!busy) onClose() }, enabled = !busy)
        Btn(tr("Exportar"), ::run, icon = Ico.export, kind = Kind.PRIMARY, enabled = can)
    }) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Segmented(listOf(false to tr("Faixas separadas"), true to tr("Mixagem atual")), mixMode, { mixMode = it; result = null }, Modifier.fillMaxWidth(), fill = true, height = 38.dp)
            if (mixMode) {
                Text(tr("Um arquivo com o que você está ouvindo: volumes, mute, solo e pan de cada faixa."), color = Muted)
            } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val all = picked.size == song.stems.size
                Row(Modifier.height(28.dp), verticalAlignment = Alignment.CenterVertically) {
                    Line1(tr("Faixas"), Modifier.weight(1f), weight = FontWeight.SemiBold)
                    Line1(
                        if (all) tr("Desmarcar todas") else tr("Marcar todas"),
                        Modifier.clickable(remember { MutableInteractionSource() }, indication = null) { picked = if (all) emptySet() else song.stems.indices.toSet() },
                        color = AccentText, weight = FontWeight.SemiBold,
                    )
                }
                song.stems.indices.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { i -> Track(song.stems[i], i in picked, Modifier.weight(1f)) { picked = if (i in picked) picked - i else picked + i; result = null } }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.width(280.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Line1(tr("Formato"), weight = FontWeight.SemiBold)
                    Segmented(Export.Format.entries.map { it to it.label }, format, { format = it; result = null }, Modifier.fillMaxWidth(), fill = true, height = 40.dp)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Line1(tr("Pasta"), weight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth().height(46.dp).well(11.dp).padding(start = 14.dp, end = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Ico.folder, null, Modifier.size(18.dp), tint = Muted)
                        Spacer(Modifier.width(10.dp))
                        // The end of the path says more than its start.
                        val parts = dir.path.split(File.separatorChar)
                        Tip(dir.path, Modifier.weight(1f)) { Line1(parts.takeLast(3).joinToString(" › ")) }
                        Spacer(Modifier.width(8.dp))
                        Btn(tr("Mudar"), {
                            val ch = JFileChooser(dir.parentFile).apply { fileSelectionMode = JFileChooser.DIRECTORIES_ONLY; dialogTitle = tr("Pasta para exportar") }
                            if (ch.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) dir = File(ch.selectedFile, Export.defaultDir(song).name)
                        }, height = 36.dp, corner = 8.dp, padding = 14.dp)
                    }
                }
            }
            if (e.params.needsStretch) Row(
                Modifier.clickable(remember { MutableInteractionSource() }, indication = null) { fx = !fx }, verticalAlignment = Alignment.CenterVertically,
            ) {
                Check(fx)
                Spacer(Modifier.width(12.dp))
                Text(tr("Aplicar tom e velocidade (%d%%, %s)", (e.params.speed * 100).toInt(), (if (e.params.semitones > 0) "+" else "") + e.params.semitones))
            }
        }
    }
}

@Composable
private fun Track(id: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(11.dp)
    val def = stemDef(id)
    Row(
        modifier.height(48.dp).clip(shape).background(if (on) Color(0xFF20262D) else Color.Transparent).border(1.dp, if (on) Color(0xFF343D47) else Color(0xFF262D34), shape)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Check(on)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { StemIcon(id, if (on) def.color else Muted) }
        Spacer(Modifier.width(10.dp))
        Line1(def.label, color = if (on) Ink else Muted, weight = FontWeight.SemiBold)
    }
}

private class FileTransfer(private val files: List<File>) : Transferable {
    override fun getTransferDataFlavors() = arrayOf(DataFlavor.javaFileListFlavor)
    override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.javaFileListFlavor
    override fun getTransferData(flavor: DataFlavor): Any = files
}

/** Handle that drags a stem's FLAC file into another program (DAW, Explorer...). */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun DragOutHandle(file: File, tint: Color) {
    Box(
        Modifier.size(width = 16.dp, height = 44.dp).dragAndDropSource(drawDragDecoration = {
            drawRoundRect(tint.copy(alpha = 0.6f), size = size)
        }) {
            detectDragGestures(onDragStart = { offset ->
                startTransfer(
                    DragAndDropTransferData(
                        transferable = DragAndDropTransferable(FileTransfer(listOf(file))),
                        supportedActions = listOf(DragAndDropTransferAction.Copy),
                        dragDecorationOffset = offset,
                    ),
                )
            }, onDrag = { _, _ -> })
        },
        contentAlignment = Alignment.Center,
    ) { Tip(tr("Arraste a faixa para outro programa")) { Icon(Ico.drag, tr("Arraste a faixa para outro programa"), Modifier.size(16.dp), tint = Muted) } }
}
