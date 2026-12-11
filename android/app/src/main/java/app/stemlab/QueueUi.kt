package app.stemlab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Everything that is downloading, separating, waiting or failed. */
@Composable
fun QueueTab(onDelete: (String) -> Unit) {
    val ctx = LocalContext.current
    val songs by Library.songs.collectAsState()
    val progress by Library.progress.collectAsState()

    val running = songs.filter { it.status == "processing" || it.status == "downloading" || it.status == "pc" }
    // Oldest first: that is the order the service works through them.
    val waiting = songs.filter { it.status == "queued" }.sortedBy { it.createdAt }
    val failed = songs.filter { it.status == "error" }
    val where = if (Prefs.usePc(ctx)) Prefs.pc(ctx)?.name?.let { tr("Separação no computador %s", it) } else null

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text(tr("Fila"), Modifier.padding(start = 24.dp, top = 28.dp), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(
            where ?: tr("Separação no celular"), Modifier.padding(start = 24.dp, top = 2.dp, bottom = 14.dp),
            fontSize = 14.sp, color = Muted,
        )
        if (running.isEmpty() && waiting.isEmpty() && failed.isEmpty()) {
            Text(
                tr("Nada na fila. As músicas que você baixar aparecem aqui enquanto são separadas."),
                Modifier.padding(horizontal = 24.dp), color = Muted, fontSize = 16.sp,
            )
        }
        LazyColumn(
            Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 220.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (running.isNotEmpty()) item(key = "h1") { Header(tr("Em andamento")) }
            items(running, key = { it.id }) { song ->
                val prog = progress[song.id]
                QueueRow(song, prog?.let { "${it.first} · ${(it.second * 100).toInt()}%" } ?: tr("Iniciando"), Accent, prog?.second ?: 0f) {
                    IconButton(onClick = { cancelJob(ctx, song) }) { Icon(Icons.Rounded.Close, tr("Cancelar"), tint = Muted) }
                }
            }
            if (waiting.isNotEmpty()) item(key = "h2") { Header(tr("Aguardando (%d)", waiting.size)) }
            items(waiting, key = { it.id }) { song ->
                QueueRow(song, song.artist.ifEmpty { tr("Na fila") }, Muted, null) {
                    IconButton(onClick = { onDelete(song.id) }) { Icon(Icons.Rounded.Close, tr("Cancelar"), tint = Muted) }
                }
            }
            if (failed.isNotEmpty()) item(key = "h3") { Header(tr("Com erro (%d)", failed.size)) }
            items(failed, key = { it.id }) { song ->
                QueueRow(song, song.error ?: tr("Erro desconhecido"), Danger, null) {
                    IconButton(onClick = {
                        Library.save(ctx, song.copy(status = "queued", error = null))
                        SeparationService.enqueue(ctx, song.id)
                    }) { Icon(Icons.Rounded.Refresh, tr("Tentar novamente"), tint = Color.White) }
                    IconButton(onClick = { onDelete(song.id) }) { Icon(Icons.Rounded.Close, tr("Remover"), tint = Muted) }
                }
            }
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(text, Modifier.padding(start = 8.dp, top = 10.dp, bottom = 2.dp), fontSize = 15.sp, color = Muted)
}

@Composable
private fun QueueRow(song: Song, sub: String, subColor: Color, fraction: Float?, actions: @Composable () -> Unit) {
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBg).padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(coverPath(ctx, song.id), Modifier.size(48.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(song.title, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, fontSize = 14.sp, color = subColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (fraction != null) {
                LinearProgressIndicator(
                    progress = { fraction }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp),
                    color = Accent, trackColor = Panel, gapSize = 0.dp, drawStopIndicator = {},
                )
            }
        }
        actions()
    }
}

/** Cancel button of a song that is downloading or being separated, here or on the PC. */
private fun cancelJob(ctx: android.content.Context, song: Song) {
    if (song.status == "pc") {
        // Sent to the PC: the PC drops it first, so the next sync does not bring it back.
        Library.setProgress(song.id, tr("Cancelando"), 0f)
        kotlin.concurrent.thread(isDaemon = true) {
            Sync.cancelOnPc(song.id)
            Library.clearProgress(song.id)
            Setlists.purgeSong(ctx, song.id)
            Library.delete(ctx, song.id)
        }
    } else {
        SeparationService.cancel(song.id)
    }
}
