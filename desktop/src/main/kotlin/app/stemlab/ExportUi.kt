package app.stemlab

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.unit.sp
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

    Modal(tr("Exportar"), { if (!busy) onClose() }, width = 560.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(tr("Faixas separadas"), { mixMode = false }, active = !mixMode)
            Pill(tr("Mixagem atual"), { mixMode = true }, active = mixMode)
        }
        Spacer(Modifier.height(12.dp))
        if (mixMode) {
            Text(tr("Um arquivo com o que você está ouvindo: volumes, mute, solo e pan de cada faixa."), fontSize = 13.sp, color = Muted)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Escolha as faixas (um arquivo por faixa)"), Modifier.weight(1f), fontSize = 13.sp, color = Muted)
                Text(
                    if (picked.size == song.stems.size) tr("Desmarcar todas") else tr("Marcar todas"),
                    Modifier.clip(RoundedCornerShape(6.dp)).clickable {
                        picked = if (picked.size == song.stems.size) emptySet() else song.stems.indices.toSet()
                    }.padding(4.dp),
                    fontSize = 13.sp, color = Accent,
                )
            }
            song.stems.forEachIndexed { i, id ->
                val def = stemDef(id)
                val on = i in picked
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable { picked = if (on) picked - i else picked + i }
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (on) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, null, Modifier.size(20.dp), tint = if (on) Accent else Muted)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { StemIcon(id, def.color) }
                    Spacer(Modifier.width(8.dp))
                    Text(def.label, fontSize = 14.sp)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(tr("Formato"), fontSize = 13.sp, color = Muted)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Export.Format.entries.forEach { f -> Pill(f.label, { format = f }, active = format == f) }
            Spacer(Modifier.width(8.dp))
            Text(
                when (format) {
                    Export.Format.WAV -> tr("24 bits, sem compressão")
                    Export.Format.FLAC -> tr("24 bits, sem perda e menor")
                    Export.Format.MP3 -> tr("320 kbps, para ouvir e mandar")
                },
                fontSize = 12.sp, color = Muted,
            )
        }
        if (e.params.needsStretch) {
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.clip(RoundedCornerShape(6.dp)).clickable { fx = !fx }.padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (fx) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, null, Modifier.size(20.dp), tint = if (fx) Accent else Muted)
                Spacer(Modifier.width(8.dp))
                Text(tr("Aplicar tom e velocidade (%d%%, %s)", (e.params.speed * 100).toInt(), (if (e.params.semitones > 0) "+" else "") + e.params.semitones), fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Folder, null, Modifier.size(18.dp), tint = Muted)
            Spacer(Modifier.width(8.dp))
            Text(dir.path, Modifier.weight(1f), fontSize = 12.sp, color = Muted, maxLines = 2)
            Pill(tr("Mudar"), {
                val ch = JFileChooser(dir.parentFile).apply { fileSelectionMode = JFileChooser.DIRECTORIES_ONLY; dialogTitle = tr("Pasta para exportar") }
                if (ch.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) dir = File(ch.selectedFile, Export.defaultDir(song).name)
            })
        }
        Spacer(Modifier.height(16.dp))
        progress?.let { (label, f) ->
            Text(label, fontSize = 13.sp, color = Accent)
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(progress = { f }, modifier = Modifier.fillMaxWidth(), color = Accent, trackColor = Panel)
            Spacer(Modifier.height(12.dp))
        }
        result?.let { Text(it, fontSize = 13.sp, color = Accent); Spacer(Modifier.height(10.dp)) }
        error?.let { Text(it, fontSize = 13.sp, color = Danger); Spacer(Modifier.height(10.dp)) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            if (result != null) {
                Pill(tr("Abrir pasta"), { runCatching { java.awt.Desktop.getDesktop().open(dir) } }, icon = Icons.Rounded.FolderOpen)
                Spacer(Modifier.width(8.dp))
            }
            Pill(tr("Fechar"), { if (!busy) onClose() }, enabled = !busy)
            Spacer(Modifier.width(8.dp))
            val can = !busy && (mixMode || picked.isNotEmpty())
            Pill(tr("Exportar"), {
                result = null; error = null
                val stems = if (mixMode) emptyList() else picked.sorted()
                val f = format; val d = dir; val apply = fx
                thread(name = "export") {
                    runCatching { Export.run(song, e.params, stems, f, apply, d) }
                        .onSuccess { result = if (it.size == 1) tr("Pronto: %s", it[0].name) else tr("Pronto: %d arquivos salvos", it.size) }
                        .onFailure { Log.error("Falha ao exportar", it); error = it.message ?: tr("Falha ao exportar") }
                }
            }, icon = Icons.Rounded.FileDownload, primary = can, enabled = can)
        }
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
        Modifier.size(width = 16.dp, height = 30.dp).dragAndDropSource(drawDragDecoration = {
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
    ) { Icon(Icons.Rounded.DragIndicator, tr("Arraste a faixa para outro programa"), Modifier.size(16.dp), tint = Muted) }
}

@Suppress("unused")
private val unusedWeight = FontWeight.Normal
