package app.stemlab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

fun qualityName(q: String): String = when (q) {
    Quality.TURBO -> tr("Turbo")
    Quality.FAST -> tr("Rápida")
    else -> tr("Máxima")
}

/** Puts a song that failed or was cancelled back in the queue. */
fun retry(s: Song) {
    Library.save(s.copy(status = "queued", error = null))
    Worker.enqueue(s.id)
}

@Composable
fun QueueScreen() {
    val songs by Library.songs.collectAsState()
    val progress by Library.progress.collectAsState()
    val running = songs.filter { it.status == "processing" }
    val waiting = songs.filter { it.status == "queued" }.sortedBy { it.createdAt }
    val failed = songs.filter { it.status == "error" }

    Column(Modifier.fillMaxSize()) {
        ScreenTitle(tr("Fila"), listOfNotNull(
            running.size.takeIf { it > 0 }?.let { tr("%d separando", it) },
            waiting.size.takeIf { it > 0 }?.let { tr("%d aguardando", it) },
        ).joinToString(", ")) {
            Btn(tr("Adicionar arquivo"), ::pickAndImport, icon = Ico.file)
        }
        if (running.isEmpty() && waiting.isEmpty() && failed.isEmpty()) {
            EmptyState(Ico.download, tr("Nada na fila"), tr("As músicas que você buscar ou adicionar aparecem aqui enquanto são separadas, uma por vez.")) {
                Btn(tr("Buscar música"), { Nav.screen = Screen.Search }, icon = Ico.search, kind = Kind.PRIMARY)
            }
            return@Column
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 32.dp, end = 32.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            running.forEach { Running(it, progress[it.id]) }
            if (waiting.isNotEmpty()) Column {
                SectionTitle(tr("Aguardando"), Modifier.padding(top = 10.dp, bottom = 6.dp))
                waiting.forEachIndexed { i, s ->
                    QueueRow(s, if (i == 0) tr("Próxima da fila") else tr("%dª na fila", i + 1), Muted) {
                        Btn("", { Worker.cancel(s.id); Library.delete(s.id) }, icon = Ico.close, kind = Kind.QUIET, tip = tr("Tirar da fila"))
                    }
                }
            }
            if (failed.isNotEmpty()) Column {
                SectionTitle(tr("Com erro"), Modifier.padding(top = 10.dp, bottom = 6.dp))
                failed.forEach { s ->
                    QueueRow(s, s.error ?: tr("Erro"), Danger) {
                        Btn(tr("Tentar de novo"), { retry(s) }, icon = Ico.reset)
                        Btn("", { Library.delete(s.id) }, icon = Ico.close, kind = Kind.QUIET, tip = tr("Remover"))
                    }
                }
            }
        }
    }
}

/** The song being separated: each step with its own bar, the whole percentage and the time left. */
@Composable
private fun Running(s: Song, p: Progress?) {
    val quality = Worker.qualityOf(s.id)
    val steps = Progress.steps(quality)
    val now = p ?: Progress(tr("Começando"), 0f)
    Column(Modifier.fillMaxWidth().raised(16.dp).padding(22.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cover(coverPath(s.id), Modifier.size(72.dp), 12.dp)
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Line1(s.title, size = Fs.big, weight = FontWeight.Bold)
                Line1(listOf(s.artist, tr("qualidade %s", qualityName(quality))).filter { it.isNotEmpty() }.joinToString(" · "), color = Muted)
            }
            Spacer(Modifier.width(18.dp))
            Column(horizontalAlignment = Alignment.End) {
                Line1("${(now.overall * 100).roundToInt()}%", size = Fs.title, weight = FontWeight.Bold)
                Line1(now.secondsLeft?.let { leftText(it) } ?: now.label, color = Muted)
            }
            Spacer(Modifier.width(18.dp))
            Btn(tr("Cancelar"), { Worker.cancel(s.id); Library.save(s.copy(status = "error", error = tr("Cancelada"))) }, icon = Ico.close)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            steps.forEachIndexed { i, name ->
                val done = if (i < now.step) 1f else if (i == now.step) now.stepFraction else 0f
                Column(Modifier.weight(1f)) {
                    Bar(done, Modifier.fillMaxWidth())
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (i < now.step) { Icon(Ico.check, null, Modifier.size(14.dp), tint = Accent); Spacer(Modifier.width(5.dp)) }
                        Line1(tr(name), color = if (i == now.step) Ink else Muted, weight = if (i <= now.step) FontWeight.SemiBold else FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueRow(s: Song, note: String, noteColor: Color, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().height(68.dp).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(coverPath(s.id), Modifier.size(46.dp), 9.dp)
        Column(Modifier.weight(1f).padding(start = 6.dp)) {
            Line1(s.title, size = Fs.item, weight = FontWeight.SemiBold)
            Line1(note, color = noteColor)
        }
        trailing()
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF20262C)))
}
