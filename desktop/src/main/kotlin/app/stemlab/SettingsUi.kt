package app.stemlab

import kotlin.concurrent.thread
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private enum class SettingsTab(private val pt: String, val icon: ImageVector) {
    AUDIO(tk("Áudio"), Icons.Rounded.VolumeUp),
    SEPARATION(tk("Separação"), Icons.Rounded.Tune),
    PHONE(tk("Celular"), Icons.Rounded.PhoneAndroid),
    ABOUT(tk("Atalhos e sobre"), Icons.Rounded.Info);

    val label: String get() = tr(pt)
}

@Composable
fun SettingsScreen() {
    var tab by remember { mutableStateOf(SettingsTab.AUDIO) }

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
        Text(tr("Configurações"), Modifier.padding(top = 24.dp, bottom = 14.dp), fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsTab.entries.forEach { t ->
                Pill(t.label, { tab = t }, icon = t.icon, active = tab == t)
            }
        }
        Spacer(Modifier.height(14.dp))
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            Column(Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                when (tab) {
                    SettingsTab.AUDIO -> AudioSettingsTab()
                    SettingsTab.SEPARATION -> SeparationSettingsTab()
                    SettingsTab.PHONE -> PhoneSettingsTab()
                    SettingsTab.ABOUT -> AboutSettingsTab()
                }
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun AudioSettingsTab() {
    var autoPlay by remember { mutableStateOf(Prefs.autoPlay) }
    var output by remember { mutableStateOf(Prefs.output) }
    val devices = remember { AudioOut.devices() }

    Header(tr("Saída de som"), first = true)
    Text(
        tr("Escolha onde o Ensaia toca. Ele usa o som normal do Windows, então pode tocar na mesma interface que o Superior Drummer usa pelo ASIO. Toque em \"Testar\" para ouvir um bipe na saída escolhida."),
        color = Muted,
        fontSize = 13.sp,
    )
    Spacer(Modifier.height(10.dp))
    (listOf<String?>(null) + devices).forEach { d ->
        Row(
            Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(10.dp)).background(CardBg)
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

    Header(tr("Ao abrir uma música"))
    Choice(Icons.Rounded.PlayArrow, tr("Tocar automaticamente"), tr("A música começa assim que abre."), autoPlay) { autoPlay = true; Prefs.autoPlay = true }
    Choice(Icons.Rounded.Pause, tr("Começar pausada"), tr("A música abre parada e você dá o play."), !autoPlay) { autoPlay = false; Prefs.autoPlay = false }

    Header(tr("Contagem antes de começar"))
    Text(
        tr("Vale para todas as músicas: o metrônomo conta antes de a música começar do início. Precisa das batidas detectadas."),
        color = Muted,
        fontSize = 13.sp,
    )
    Spacer(Modifier.height(10.dp))
    var countIn by remember { mutableStateOf(Prefs.countIn) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0 to tr("Desligada"), 1 to tr("4 tempos"), 2 to tr("8 tempos")).forEach { (v, l) ->
            Pill(l, {
                countIn = v
                Prefs.countIn = v
                Playback.engine?.let { e -> e.countIn = v; Playback.revision++ }
            }, active = countIn == v)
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
            },
            tr(m.label),
            tr(m.text),
            mode == m,
        ) {
            mode = m
            Prefs.playMode = m
            Playback.engine?.params?.applyMode(m)
            Playback.revision++
        }
    }

    Header(tr("Idioma"))
    var pick by remember { mutableStateOf(Prefs.language) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(tr("Automático (%s)", I18n.system.label), { pick = null; I18n.choose(null) }, active = pick == null)
        Lang.entries.forEach { l ->
            Pill(l.label, { pick = l; I18n.choose(l) }, active = pick == l)
        }
    }
}

@Composable
private fun SeparationSettingsTab() {
    var quality by remember { mutableStateOf(Prefs.quality) }
    Header(tr("Separação"), first = true)
    EngineSection(quality)
    Spacer(Modifier.height(18.dp))
    Text(tr("Qualidade da separação"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(4.dp))
    Text(
        if (SepEngine.hasNvidia) tr("Vale para as próximas músicas. O celular pode pedir outra qualidade para as músicas que ele manda.")
        else tr("Vale para as próximas músicas, inclusive as que o celular manda."),
        Modifier.padding(bottom = 8.dp),
        color = Muted,
        fontSize = 13.sp,
    )
    for ((q, icon, title, text) in qualityOptions()) {
        Choice(icon, title, text, quality == q) { quality = q; Prefs.quality = q }
    }
    Spacer(Modifier.height(14.dp))
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CardBg).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(tr("Músicas ficam em %s", Paths.songs.path), Modifier.weight(1f), color = Muted, fontSize = 13.sp)
        Spacer(Modifier.width(12.dp))
        Pill(tr("Abrir pasta"), { runCatching { java.awt.Desktop.getDesktop().open(Paths.songs) } }, icon = Icons.Rounded.FolderOpen)
    }
}

@Composable
private fun PhoneSettingsTab() {
    Header(tr("Celular"), first = true)
    val problem by SyncServer.problem.collectAsState()
    val phones by SyncServer.phones.collectAsState()
    val recent = phones.filterValues { System.currentTimeMillis() - it < 10 * 60_000 }.keys
    Text(
        problem ?: (tr("O celular encontra este computador sozinho quando os dois estão no mesmo Wi-Fi. Na primeira vez, este computador pergunta se você permite a conexão.") + " " +
            if (recent.isEmpty()) tr("Nenhum celular conectou nos últimos minutos.") else tr("Conectado recentemente: %s", recent.joinToString())),
        color = if (problem != null) Danger else Muted,
        fontSize = 13.sp,
    )
    Spacer(Modifier.height(14.dp))
    Text(tr("Celulares autorizados"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    PairedDevicesList()
}

@Composable
private fun AboutSettingsTab() {
    Header(tr("Sobre e suporte"), first = true)
    Text("Ensaia ${AppInfo.version}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(4.dp))
    Text(
        tr("Achou um problema? Copie as informações para suporte e cole no relato. Elas trazem a versão, o computador e os últimos erros do app, sem nenhuma música nem dado pessoal."),
        color = Muted,
        fontSize = 13.sp,
    )
    Spacer(Modifier.height(10.dp))
    var copied by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(if (copied) tr("Copiado") else tr("Copiar informações para suporte"), { Support.copy(); copied = true }, icon = Icons.Rounded.ContentCopy)
        Pill(tr("Relatar um problema"), { AppInfo.openIssues() }, icon = Icons.Rounded.BugReport)
        Pill(tr("Abrir registro de erros"), { runCatching { java.awt.Desktop.getDesktop().open(Log.file) } }, icon = Icons.Rounded.Description, enabled = Log.file.exists())
    }
    Updates.available.value?.let { r ->
        val dl = Updates.downloading.value
        Spacer(Modifier.height(12.dp))
        if (dl != null) {
            Text(tr("Baixando a versão %s (%d%%)...", r.version, (dl * 100).roundToInt()), fontSize = 13.sp, color = Accent)
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(progress = { dl }, modifier = Modifier.width(260.dp), color = Accent, trackColor = Panel)
        } else {
            Pill(tr("Atualizar para a versão %s", r.version), { Updates.install(r) }, icon = Icons.Rounded.Download, primary = true)
        }
    }
    Updates.error.value?.let { err ->
        Spacer(Modifier.height(6.dp))
        Text(err, fontSize = 12.sp, color = Danger)
    }

    Header(tr("Atalhos de teclado"))
    listOf(
        tr("Espaço") to tr("Tocar / pausar"),
        "← / →" to tr("Voltar / avançar 5 segundos"),
        "Home" to tr("Voltar ao começo"),
        tr("1 a 7") to tr("Mutar a faixa correspondente"),
        "Shift + 1..7" to tr("Solar a faixa correspondente"),
        "0" to tr("Desmutar e tirar o solo de todas as faixas"),
        "M" to tr("Ligar / desligar o metrônomo"),
        "L" to tr("Repetir 4 compassos / tirar o loop"),
        "↑ / ↓" to tr("Volume geral"),
        "PgUp / PgDn" to tr("Música anterior / próxima da setlist"),
        "Ctrl + scroll" to tr("Aproximar ou afastar a linha do tempo"),
        "P" to tr("Modo palco (Esc sai)"),
        "Ctrl+E" to tr("Exportar"),
    ).forEach { (k, v) ->
        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Tag(k, Modifier.width(120.dp))
            Spacer(Modifier.width(12.dp))
            Text(v, fontSize = 13.sp, color = Muted)
        }
    }
}

/** Status of the separation engine, with a button to download it ahead of the first song. */
@Composable
private fun EngineSection(quality: String) {
    val engine = SepEngine.location
    var installed by remember(quality) { mutableStateOf(SepEngine.installed && SepEngine.modelsReady(quality)) }
    var busy by remember { mutableStateOf<String?>(null) }
    val where = if (SepEngine.hasNvidia) tr("na placa de vídeo") else tr("no processador (sem placa NVIDIA a separação é bem mais lenta)")
    Text(
        when {
            busy != null -> busy!!
            installed -> tr("Motor de separação pronto: até 7 faixas (voz, backing vocals, bateria, baixo, guitarra, piano e outros) em FLAC, %s.", where)
            !engine.managed -> tr("Modelos ainda não baixados: são baixados na primeira separação.")
            else -> tr("O motor de separação (até 3 GB de bibliotecas e 1,6 GB de modelos) é baixado na primeira separação. Ele vai rodar %s.", where)
        },
        color = Muted,
        fontSize = 13.sp,
    )
    if (!installed && busy == null && Worker.current == null) {
        Spacer(Modifier.height(8.dp))
        Pill(tr("Baixar agora"), {
            busy = Worker.stageLabel("libs")
            thread(isDaemon = true) {
                busy = runCatching {
                    SepEngine.install { stage, f -> busy = "${Worker.stageLabel(stage)}: ${(f * 100).toInt()}%" }
                    SepEngine.downloadModels(quality) { stage, f -> busy = "${Worker.stageLabel(stage)}: ${(f * 100).toInt()}%" }
                }.exceptionOrNull()?.let { tr("Não foi possível baixar: %s", it.message) }
                installed = SepEngine.installed && SepEngine.modelsReady(quality)
            }
        }, icon = Icons.Rounded.Download)
    }
    if (engine.managed && SepEngine.managedDir.exists()) {
        Spacer(Modifier.height(6.dp))
        Text(tr("Motor em %s", SepEngine.managedDir.path), color = Muted, fontSize = 13.sp)
    }
}

private data class QualityOption(val id: String, val icon: ImageVector, val title: String, val text: String)

/** Times measured on an RTX 3060 and, without an NVIDIA card, on a Ryzen 5 5600X. */
private fun qualityOptions(): List<QualityOption> {
    val nvidia = SepEngine.hasNvidia
    fun text(what: String, time: String) =
        what + " " + if (nvidia) tr("Cerca de %s por música de 4 minutos.", time) else tr("Sem placa NVIDIA, leva meia hora ou mais por música.")
    return listOf(
        QualityOption(Quality.MAX, Icons.Rounded.HighQuality, tr("Máxima"), text(tr("7 faixas com o melhor resultado."), "1min35")),
        QualityOption(Quality.BALANCED, Icons.Rounded.Tune, tr("Equilibrada"), text(tr("7 faixas, quase igual à máxima."), "1min05")),
        QualityOption(Quality.FAST, Icons.Rounded.Bolt, tr("Rápida"), text(tr("6 faixas: a voz não é dividida em principal e backing."), "40 s")),
        QualityOption(
            Quality.TURBO, Icons.Rounded.RocketLaunch, tr("Turbo"),
            tr("6 faixas, com um pouco mais de som vazando de uma para a outra.") + " " +
                if (nvidia) tr("Cerca de %s por música de 4 minutos.", "12 s")
                else tr("Recomendada para este PC: cerca de 3 minutos por música de 4 minutos."),
        ),
    )
}

@Composable
private fun Header(text: String, first: Boolean = false) {
    Text(text, Modifier.padding(top = if (first) 6.dp else 26.dp, bottom = 10.dp), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Choice(icon: ImageVector, title: String, text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(CardBg)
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
