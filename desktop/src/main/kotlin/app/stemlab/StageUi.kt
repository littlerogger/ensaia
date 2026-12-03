package app.stemlab

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** Full-screen view for playing live: big title, next song, time left and a beat light. */
@Composable
fun StageScreen() {
    val e = Playback.engine
    val song = Playback.song
    var pos by remember(e) { mutableLongStateOf(0L) }
    var playing by remember(e) { mutableStateOf(false) }
    var beat by remember(e) { mutableStateOf(-1) }
    var count by remember(e) { mutableStateOf(0) }
    LaunchedEffect(e) {
        while (e != null) {
            withFrameNanos { }
            pos = e.position
            playing = e.playing
            count = e.countBeat
            val b = e.grid?.beats
            beat = if (b != null && b.isNotEmpty()) b.binarySearch(pos).let { if (it < 0) -it - 2 else it } else -1
            if (e.ended) { e.ended = false; if (Playback.nextId() != null) Playback.skip(true) }
        }
    }
    val beats = e?.grid?.beats
    val sinceBeat = if (beats != null && beat >= 0 && beat < beats.size) pos - beats[beat] else Long.MAX_VALUE
    val flash = playing && sinceBeat < SAMPLE_RATE / 10
    val downbeat = beat >= 0 && beat % 4 == 0

    Box(Modifier.fillMaxSize().background(Color(0xFF07090B))) {
        Box(
            Modifier.align(Alignment.TopEnd).padding(20.dp).size(44.dp).clip(CircleShape).background(Panel)
                .clickable { Nav.stage = false },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Close, tr("Sair do modo palco (Esc)"), tint = Color.White) }

        if (e == null || song == null) {
            Text(tr("Abra uma música ou toque uma setlist para usar o modo palco."), Modifier.align(Alignment.Center), color = Muted, fontSize = 22.sp)
            return@Box
        }
        val total = e.totalFrames.coerceAtLeast(1)
        val q = Playback.queue
        val idx = q.indexOf(song.id)
        val next = Playback.nextId()?.let { Library.get(it) }

        Column(Modifier.fillMaxSize().padding(horizontal = 60.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (idx >= 0 && q.size > 1) tr("%s  ·  %d de %d", Playback.queueName, idx + 1, q.size) else " ",
                fontSize = 22.sp, color = Muted,
            )
            Spacer(Modifier.weight(1f))
            Text(song.title, fontSize = 84.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2,
                overflow = TextOverflow.Ellipsis, lineHeight = 92.sp)
            if (song.artist.isNotEmpty()) Text(song.artist, fontSize = 32.sp, color = Muted)
            Spacer(Modifier.height(36.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                // Beat light: bright on every beat, accent colour on the first beat of the bar.
                Box(
                    Modifier.size(90.dp).clip(CircleShape).background(
                        when {
                            count > 0 -> Accent
                            flash && downbeat -> Accent
                            flash -> Color.White
                            else -> Color(0xFF1C2026)
                        },
                    ),
                    contentAlignment = Alignment.Center,
                ) { if (count > 0) Text("$count", fontSize = 48.sp, fontWeight = FontWeight.Bold, color = Color(0xFF06343A)) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(e.grid?.let { "${(it.bpm * e.params.speed).roundToInt()}" } ?: "–", fontSize = 64.sp, fontWeight = FontWeight.Bold)
                    Text("BPM", fontSize = 18.sp, color = Muted)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("-" + fmtSec((total - pos) / SAMPLE_RATE), fontSize = 64.sp, fontWeight = FontWeight.Bold)
                    Text(tr("restante"), fontSize = 18.sp, color = Muted)
                }
            }
            Spacer(Modifier.height(30.dp))
            LinearProgressIndicator(
                progress = { pos.toFloat() / total }, modifier = Modifier.fillMaxWidth(0.8f).height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = Accent, trackColor = Panel,
            )
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(64.dp).clip(CircleShape).clickable(enabled = Playback.prevId() != null) { Playback.skip(false) }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.SkipPrevious, tr("Música anterior"), Modifier.size(44.dp), tint = if (Playback.prevId() != null) Color.White else Muted.copy(alpha = 0.3f))
                }
                Spacer(Modifier.width(24.dp))
                Box(Modifier.size(96.dp).clip(CircleShape).background(Accent).clickable { e.toggle() }, contentAlignment = Alignment.Center) {
                    Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tr("Tocar"), Modifier.size(60.dp), tint = Color(0xFF06343A))
                }
                Spacer(Modifier.width(24.dp))
                Box(Modifier.size(64.dp).clip(CircleShape).clickable(enabled = next != null) { Playback.skip(true) }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.SkipNext, tr("Próxima música"), Modifier.size(44.dp), tint = if (next != null) Color.White else Muted.copy(alpha = 0.3f))
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(next?.let { tr("Próxima: %s", it.title) } ?: if (idx >= 0 && q.size > 1) tr("Última música da setlist") else " ", fontSize = 26.sp, color = Muted)
            Spacer(Modifier.height(8.dp))
            Text(tr("Espaço: tocar/pausar   ·   ← →: música anterior/próxima   ·   M: metrônomo   ·   Esc: sair"), fontSize = 14.sp, color = Muted.copy(alpha = 0.6f))
        }
    }
}
