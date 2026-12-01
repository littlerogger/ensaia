package app.stemlab

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun QueueScreen() {
    val songs by Library.songs.collectAsState()
    val progress by Library.progress.collectAsState()
    val running = songs.filter { it.status == "processing" }
    val waiting = songs.filter { it.status == "queued" }.sortedBy { it.createdAt }
    val failed = songs.filter { it.status == "error" }

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp).verticalScroll(rememberScrollState())) {
        Text("Fila", Modifier.padding(top = 24.dp, bottom = 6.dp), fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("A separação usa a placa de vídeo do computador, uma música por vez.", color = Muted, fontSize = 13.sp)
        if (running.isEmpty() && waiting.isEmpty() && failed.isEmpty()) {
            Text("Nada na fila.", Modifier.padding(top = 30.dp), color = Muted)
        }
        Section("Em andamento", running.size)
        running.forEach { s ->
            val p = progress[s.id]
            QueueRow(s) {
                Column(Modifier.width(260.dp)) {
                    Text(p?.first ?: "Começando", fontSize = 12.sp, color = Accent)
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(progress = { p?.second ?: 0f }, modifier = Modifier.fillMaxWidth(), color = Accent, trackColor = Panel)
                }
                Spacer(Modifier.width(12.dp))
                Pill("Cancelar", { Worker.cancel(s.id); Library.save(s.copy(status = "error", error = "Cancelada")) }, icon = Icons.Rounded.Close)
            }
        }
        Section("Aguardando", waiting.size)
        waiting.forEachIndexed { i, s ->
            QueueRow(s) {
                Text("${i + 1}º na fila", fontSize = 12.sp, color = Muted)
                Spacer(Modifier.width(12.dp))
                Pill("Remover", { Worker.cancel(s.id); Library.delete(s.id) }, icon = Icons.Rounded.Close)
            }
        }
        Section("Com erro", failed.size)
        failed.forEach { s ->
            QueueRow(s) {
                Text(s.error ?: "Erro", Modifier.width(320.dp), fontSize = 12.sp, color = Danger, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(12.dp))
                Pill("Tentar de novo", { Library.save(s.copy(status = "queued", error = null)); Worker.enqueue(s.id) }, icon = Icons.Rounded.Refresh)
                Spacer(Modifier.width(6.dp))
                Pill("Remover", { Library.delete(s.id) }, icon = Icons.Rounded.Close)
            }
        }
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun Section(title: String, count: Int) {
    if (count == 0) return
    Text("$title · $count", Modifier.padding(top = 24.dp, bottom = 8.dp), fontSize = 13.sp, color = Muted, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun QueueRow(s: Song, trailing: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(10.dp)).background(CardBg).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(coverPath(s.id), Modifier.size(44.dp), 6.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.title, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.artist.ifEmpty { " " }, fontSize = 12.sp, color = Muted, maxLines = 1)
        }
        trailing()
    }
}
