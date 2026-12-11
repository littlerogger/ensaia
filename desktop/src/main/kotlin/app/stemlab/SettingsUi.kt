package app.stemlab

import kotlin.concurrent.thread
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
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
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
        Text(tr("Configurações"), Modifier.padding(top = 24.dp, bottom = 8.dp), fontSize = 26.sp, fontWeight = FontWeight.Bold)

        Header(tr("Idioma"))
        var pick by remember { mutableStateOf(Prefs.language) }
        Row {
            Pill(tr("Automático (%s)", I18n.system.label), { pick = null; I18n.choose(null) }, active = pick == null)
            Lang.entries.forEach { l ->
                Spacer(Modifier.width(8.dp))
                Pill(l.label, { pick = l; I18n.choose(l) }, active = pick == l)
            }
        }

        Header(tr("Saída de som"))
        Text(
            tr("Escolha onde o Ensaia toca. Ele usa o som normal do Windows, então pode tocar na mesma interface que o Superior Drummer usa pelo ASIO. Toque em \"Testar\" para ouvir um bipe na saída escolhida."),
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
                Text(d ?: tr("Padrão do Windows"), Modifier.weight(1f), fontSize = 14.sp)
                Pill(tr("Testar"), { AudioOut.test(d) })
                Spacer(Modifier.width(8.dp))
                if (output == d) Icon(Icons.Rounded.Check, null, tint = Accent) else Spacer(Modifier.size(24.dp))
            }
        }

        Header(tr("Celular"))
        val problem by SyncServer.problem.collectAsState()
        val phones by SyncServer.phones.collectAsState()
        val recent = phones.filterValues { System.currentTimeMillis() - it < 10 * 60_000 }.keys
        Text(
            problem ?: (tr("O celular encontra este computador sozinho quando os dois estão no mesmo Wi-Fi. Na primeira vez, este computador pergunta se você permite a conexão.") + " " +
                if (recent.isEmpty()) tr("Nenhum celular conectou nos últimos minutos.") else tr("Conectado recentemente: %s", recent.joinToString())),
            Modifier.width(720.dp), color = if (problem != null) Danger else Muted, fontSize = 13.sp,
        )
        Spacer(Modifier.height(10.dp))
        Text(tr("Celulares autorizados"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        PairedDevicesList()

        Header(tr("Ao abrir uma música"))
        Choice(Icons.Rounded.PlayArrow, tr("Tocar automaticamente"), tr("A música começa assim que abre."), autoPlay) { autoPlay = true; Prefs.autoPlay = true }
        Choice(Icons.Rounded.Pause, tr("Começar pausada"), tr("A música abre parada e você dá o play."), !autoPlay) { autoPlay = false; Prefs.autoPlay = false }

        Header(tr("Contagem antes de começar"))
        Text(
            tr("Vale para todas as músicas: o metrônomo conta antes de a música começar do início. Precisa das batidas detectadas."),
            Modifier.width(720.dp), color = Muted, fontSize = 13.sp,
        )
        Spacer(Modifier.height(10.dp))
        var countIn by remember { mutableStateOf(Prefs.countIn) }
        Row {
            listOf(0 to tr("Desligada"), 1 to tr("4 tempos"), 2 to tr("8 tempos")).forEach { (v, l) ->
                Pill(l, {
                    countIn = v
                    Prefs.countIn = v
                    // The open song follows right away.
                    Playback.engine?.let { e -> e.countIn = v; Playback.revision++ }
                }, active = countIn == v)
                Spacer(Modifier.width(8.dp))
            }
        }

        Header(tr("Modo: o que você toca"))
        var mode by remember { mutableStateOf(Prefs.playMode) }
        PlayMode.entries.forEach { m ->
            Choice(
                when (m) {
                    PlayMode.ALL -> Icons.Rounded.GraphicEq
                    PlayMode.SINGER -> Icons.Rounded.Mic
                    PlayMode.KEYS -> Icons.Rounded.Piano
                    else -> Icons.Rounded.MusicNote
                }, tr(m.label), tr(m.text), mode == m,
            ) {
                mode = m
                Prefs.playMode = m
                Playback.engine?.params?.applyMode(m)
                Playback.revision++
            }
        }

        Header(tr("Separação"))
        EngineSection()
        Spacer(Modifier.height(10.dp))
        Text(tr("Qualidade da separação"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(
            tr("Vale para as próximas músicas. O celular pode pedir outra qualidade para as músicas que ele manda."),
            Modifier.width(720.dp).padding(bottom = 6.dp), color = Muted, fontSize = 13.sp,
        )
        var quality by remember { mutableStateOf(Prefs.quality) }
        for ((q, icon, title, text) in qualityOptions()) {
            Choice(icon, title, text, quality == q) { quality = q; Prefs.quality = q }
        }
        Spacer(Modifier.height(6.dp))
        Text(tr("Músicas ficam em %s", Paths.songs.path), color = Muted, fontSize = 13.sp)

        Header(tr("Sobre e suporte"))
        Text(tr("Ensaia %s · versão de teste", AppInfo.version), fontSize = 14.sp)
        Spacer(Modifier.height(4.dp))
        Text(
            tr("Achou um problema? Copie as informações para suporte e cole no relato. Elas trazem a versão, o computador e os últimos erros do app, sem nenhuma música nem dado pessoal."),
            Modifier.width(720.dp), color = Muted, fontSize = 13.sp,
        )
        Spacer(Modifier.height(10.dp))
        var copied by remember { mutableStateOf(false) }
        Row {
            Pill(if (copied) tr("Copiado") else tr("Copiar informações para suporte"), { Support.copy(); copied = true }, icon = Icons.Rounded.ContentCopy)
            Spacer(Modifier.width(8.dp))
            Pill(tr("Relatar um problema"), { AppInfo.openIssues() }, icon = Icons.Rounded.BugReport)
            Spacer(Modifier.width(8.dp))
            Pill(tr("Abrir registro de erros"), { runCatching { java.awt.Desktop.getDesktop().open(Log.file) } }, icon = Icons.Rounded.Description, enabled = Log.file.exists())
        }
        Updates.available.value?.let { r ->
            Spacer(Modifier.height(10.dp))
            Pill(tr("Baixar a versão %s", r.version), { AppInfo.open(r.url) }, icon = Icons.Rounded.Download, primary = true)
        }

        Header(tr("Atalhos de teclado"))
        listOf(
            tr("Espaço") to tr("Tocar / pausar"),
            "← / →" to tr("Voltar / avançar 5 segundos"),
            "Home" to tr("Voltar ao começo"),
            tr("1 a 7") to tr("Mutar a faixa correspondente"),
            "M" to tr("Ligar / desligar o metrônomo"),
            "L" to tr("Repetir 4 compassos / tirar o loop"),
            "↑ / ↓" to tr("Volume geral"),
            "PgUp / PgDn" to tr("Música anterior / próxima da setlist"),
            "P" to tr("Modo palco (Esc sai)"),
            "Ctrl+E" to tr("Exportar"),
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

/** Status of the separation engine, with a button to download it ahead of the first song. */
@Composable
private fun EngineSection() {
    val engine = SepEngine.location
    var installed by remember { mutableStateOf(SepEngine.installed && SepEngine.modelsReady) }
    var busy by remember { mutableStateOf<String?>(null) }
    val where = if (SepEngine.hasNvidia) tr("na placa de vídeo") else tr("no processador (sem placa NVIDIA a separação é bem mais lenta)")
    Text(
        when {
            busy != null -> busy!!
            installed -> tr("Motor de separação pronto: 7 faixas (voz, backing vocals, bateria, baixo, guitarra, piano e outros) em FLAC, %s.", where)
            !engine.managed -> tr("Modelos ainda não baixados: são baixados na primeira separação.")
            else -> tr("O motor de separação (cerca de 3 GB de bibliotecas e 1,6 GB de modelos) é baixado na primeira separação. Ele vai rodar %s.", where)
        },
        Modifier.width(720.dp), color = Muted, fontSize = 13.sp,
    )
    if (!installed && busy == null && Worker.current == null) {
        Spacer(Modifier.height(8.dp))
        Pill(tr("Baixar agora"), {
            busy = Worker.stageLabel("libs")
            thread(isDaemon = true) {
                busy = runCatching {
                    SepEngine.install { stage, f -> busy = "${Worker.stageLabel(stage)}: ${(f * 100).toInt()}%" }
                    SepEngine.downloadModels { stage, f -> busy = "${Worker.stageLabel(stage)}: ${(f * 100).toInt()}%" }
                }.exceptionOrNull()?.let { tr("Não foi possível baixar: %s", it.message) }
                installed = SepEngine.installed && SepEngine.modelsReady
            }
        }, icon = Icons.Rounded.Download)
    }
    if (engine.managed && SepEngine.managedDir.exists()) {
        Spacer(Modifier.height(6.dp))
        Text(tr("Motor em %s", SepEngine.managedDir.path), color = Muted, fontSize = 13.sp)
    }
}

private data class QualityOption(val id: String, val icon: ImageVector, val title: String, val text: String)

private fun qualityOptions() = listOf(
    QualityOption(Quality.MAX, Icons.Rounded.HighQuality, tr("Máxima"), tr("7 faixas com o melhor resultado. Cerca de 1min30 por música de 4 minutos.")),
    QualityOption(Quality.BALANCED, Icons.Rounded.Tune, tr("Equilibrada"), tr("7 faixas, quase igual à máxima. Cerca de 55 s por música de 4 minutos.")),
    QualityOption(Quality.FAST, Icons.Rounded.Bolt, tr("Rápida"), tr("6 faixas: a voz não é dividida em principal e backing. Cerca de 35 s por música de 4 minutos.")),
)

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
