package app.stemlab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

@Composable
fun SettingsScreen() {
    var autoPlay by remember { mutableStateOf(Prefs.autoPlay) }
    var output by remember { mutableStateOf(Prefs.output) }
    val devices = remember { AudioOut.devices() }

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp).verticalScroll(rememberScrollState())) {
        Text("Configurações", Modifier.padding(top = 24.dp, bottom = 8.dp), fontSize = 26.sp, fontWeight = FontWeight.Bold)

        Header("Saída de som")
        Text(
            "Escolha onde o Ensaia toca. Ele usa o som normal do Windows, então pode tocar na mesma interface que o " +
                "Superior Drummer usa pelo ASIO. Toque em \"Testar\" para ouvir um bipe na saída escolhida.",
            Modifier.width(720.dp), color = Muted, fontSize = 13.sp,
        )
        Spacer(Modifier.height(10.dp))
        (listOf<String?>(null) + devices).forEach { d ->
            Row(
                Modifier.width(720.dp).padding(vertical = 3.dp).clip(RoundedCornerShape(10.dp)).background(CardBg)
                    .border(1.5.dp, if (output == d) Accent else Color.Transparent, RoundedCornerShape(10.dp))
                    .clickable {
                        output = d; Prefs.output = d
                        Playback.song?.let { s -> val pos = Playback.engine?.position ?: 0; Playback.open(s.id, Playback.queue, Playback.queueName, pos, play = false) }
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (d == null) Icons.Rounded.VolumeUp else Icons.Rounded.Speaker, null, Modifier.size(20.dp), tint = if (output == d) Accent else Muted)
                Spacer(Modifier.width(12.dp))
                Text(d ?: "Padrão do Windows", Modifier.weight(1f), fontSize = 14.sp)
                Pill("Testar", { AudioOut.test(d) })
                Spacer(Modifier.width(8.dp))
                if (output == d) Icon(Icons.Rounded.Check, null, tint = Accent) else Spacer(Modifier.size(24.dp))
            }
        }

        Header("Celular")
        val problem by SyncServer.problem.collectAsState()
        val phones by SyncServer.phones.collectAsState()
        val recent = phones.filterValues { System.currentTimeMillis() - it < 10 * 60_000 }.keys
        Text(
            problem ?: ("O celular encontra este computador sozinho quando os dois estão no mesmo Wi-Fi. Na primeira vez, este computador pergunta se você permite a conexão. " +
                if (recent.isEmpty()) "Nenhum celular conectou nos últimos minutos." else "Conectado recentemente: ${recent.joinToString()}"),
            Modifier.width(720.dp), color = if (problem != null) Danger else Muted, fontSize = 13.sp,
        )
        Spacer(Modifier.height(10.dp))
        Text("Celulares autorizados", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        PairedDevicesList()

        Header("Ao abrir uma música")
        Choice(Icons.Rounded.PlayArrow, "Tocar automaticamente", "A música começa assim que abre.", autoPlay) { autoPlay = true; Prefs.autoPlay = true }
        Choice(Icons.Rounded.Pause, "Começar pausada", "A música abre parada e você dá o play.", !autoPlay) { autoPlay = false; Prefs.autoPlay = false }

        Header("Modo: o que você toca")
        var mode by remember { mutableStateOf(Prefs.playMode) }
        PlayMode.entries.forEach { m ->
            Choice(
                when (m) {
                    PlayMode.ALL -> Icons.Rounded.GraphicEq
                    PlayMode.SINGER -> Icons.Rounded.Mic
                    PlayMode.KEYS -> Icons.Rounded.Piano
                    else -> Icons.Rounded.MusicNote
                }, m.label, m.text, mode == m,
            ) {
                mode = m
                Prefs.playMode = m
                Playback.engine?.params?.applyMode(m)
                Playback.revision++
            }
        }

        Header("Separação")
        val engineOk = File(Paths.engineRoot, ".tools/pyenv-sep/Scripts/python.exe").exists()
        Text(
            if (engineOk) "Motor de separação pronto: 7 faixas (voz, backing vocals, bateria, baixo, guitarra, piano e outros) em FLAC, na placa de vídeo."
            else "Motor de separação não encontrado em ${Paths.engineRoot.path}.",
            Modifier.width(720.dp), color = if (engineOk) Muted else Danger, fontSize = 13.sp,
        )
        Spacer(Modifier.height(6.dp))
        Text("Músicas ficam em ${Paths.songs.path}", color = Muted, fontSize = 13.sp)

        Header("Atalhos de teclado")
        listOf(
            "Espaço" to "Tocar / pausar",
            "← / →" to "Voltar / avançar 5 segundos",
            "Home" to "Voltar ao começo",
            "1 a 7" to "Mutar a faixa correspondente",
            "M" to "Ligar / desligar o metrônomo",
            "L" to "Repetir 4 compassos / tirar o loop",
            "↑ / ↓" to "Volume geral",
            "PgUp / PgDn" to "Música anterior / próxima da setlist",
            "P" to "Modo palco (Esc sai)",
            "Ctrl+E" to "Exportar",
        ).forEach { (k, v) ->
            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Tag(k, Modifier.width(100.dp))
                Spacer(Modifier.width(12.dp))
                Text(v, fontSize = 13.sp, color = Muted)
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun Header(text: String) {
    Text(text, Modifier.padding(top = 28.dp, bottom = 10.dp), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Choice(icon: ImageVector, title: String, text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.width(720.dp).padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(CardBg)
            .border(1.5.dp, if (selected) Accent else Color.Transparent, RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(26.dp), tint = if (selected) Accent else Color.White)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(text, fontSize = 13.sp, color = Muted)
        }
        if (selected) Icon(Icons.Rounded.Check, null, tint = Accent)
    }
}
