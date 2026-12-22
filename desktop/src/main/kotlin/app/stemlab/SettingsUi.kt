package app.stemlab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import kotlin.concurrent.thread
import kotlin.math.roundToInt

enum class SettingsTab(private val pt: String, val icon: ImageVector) {
    SEPARATION(tk("Separação"), Ico.tune),
    AUDIO(tk("Áudio"), Ico.volume),
    PHONE(tk("Celular"), Ico.phone),
    KEYS(tk("Atalhos"), Ico.keyboard),
    LANGUAGE(tk("Idioma"), Ico.globe),
    ABOUT(tk("Sobre e suporte"), Ico.info);

    val label: String get() = tr(pt)
}

@Composable
fun SettingsScreen(start: SettingsTab = SettingsTab.SEPARATION) {
    var tab by remember { mutableStateOf(start) }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(250.dp).padding(start = 20.dp, end = 12.dp, top = 28.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Line1(tr("Ajustes"), Modifier.padding(start = 12.dp, bottom = 16.dp), Fs.title, weight = FontWeight.Bold)
            SettingsTab.entries.forEach { t ->
                val src = remember { MutableInteractionSource() }
                val hovered by src.collectIsHoveredAsState()
                val on = t == tab
                Row(
                    Modifier.fillMaxWidth().height(44.dp).rowSurface(hovered, on).hoverable(src).clickable(src, indication = null) { tab = t }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(t.icon, null, Modifier.size(19.dp), tint = if (on) Accent else Muted)
                    Spacer(Modifier.width(12.dp))
                    Line1(t.label, color = if (on || hovered) Ink else Muted, weight = FontWeight.SemiBold)
                }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 40.dp, top = 32.dp, bottom = 32.dp)) {
            Column(Modifier.widthIn(max = 1100.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                when (tab) {
                    SettingsTab.SEPARATION -> SeparationTab()
                    SettingsTab.AUDIO -> AudioTab()
                    SettingsTab.PHONE -> PhoneTab()
                    SettingsTab.KEYS -> KeysTab()
                    SettingsTab.LANGUAGE -> LanguageTab()
                    SettingsTab.ABOUT -> AboutTab()
                }
            }
        }
    }
}

/** Block of settings about one subject. */
@Composable
private fun Group(title: String, note: String = "", content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Surface).border(1.dp, Line, shape).padding(horizontal = 24.dp, vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column {
            SectionTitle(title)
            if (note.isNotEmpty()) Text(note, Modifier.padding(top = 3.dp), color = Muted)
        }
        content()
    }
}

/** Card of a choice where only one can be picked; [big] is the number that matters most in it. */
@Composable
private fun ChoiceCard(title: String, text: String, selected: Boolean, modifier: Modifier, big: String = "", onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.clip(shape).background(if (selected) AccentSoft else if (hovered) Color(0xFF232930) else CardBg)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) Accent else Color(0xFF303841), shape).hoverable(src).clickable(src, indication = null, onClick = onClick).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Line1(title, Modifier.weight(1f), Fs.item, weight = FontWeight.SemiBold)
            Radio(selected)
        }
        if (big.isNotEmpty()) Line1(big, size = Fs.big, color = if (selected) AccentText else Ink, weight = FontWeight.Bold)
        Text(text, color = if (selected) Color(0xFFB9C4CC) else Muted)
    }
}

private class Preset(val id: String, val title: String, val time: String, val text: String)

/** Times measured on an RTX 3060 and, without an NVIDIA card, on a Ryzen 5 5600X. */
private fun presets(): List<Preset> {
    val nvidia = SepEngine.hasNvidia
    return listOf(
        Preset(Quality.MAX, tr("Máxima"), if (nvidia) "1min05" else tr("30 min ou mais"), tr("7 faixas, com o melhor resultado. Separa voz principal e backing.")),
        Preset(Quality.FAST, tr("Rápida"), if (nvidia) "40 s" else tr("30 min ou mais"), tr("6 faixas. A voz fica inteira, sem dividir o backing.")),
        Preset(
            Quality.TURBO, tr("Turbo"), if (nvidia) "12 s" else if (Prefs.engineDevice == "cpu") tr("3 min") else tr("até 3 min"),
            tr("6 faixas, com um pouco mais de som vazando entre elas.") + if (nvidia) "" else " " + tr("Recomendada para este computador."),
        ),
    )
}

@Composable
private fun SeparationTab() {
    var quality by remember { mutableStateOf(Prefs.quality) }
    Group(
        tr("Qualidade da separação"),
        tr("Tempo aproximado para uma música de 4 minutos.") + " " +
            if (SepEngine.hasNvidia) tr("Vale para as próximas músicas. O celular pode pedir outra qualidade para as músicas que ele manda.")
            else tr("Vale para as próximas músicas, inclusive as que o celular manda."),
    ) {
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            presets().forEach { p -> ChoiceCard(p.title, p.text, quality == p.id, Modifier.weight(1f).fillMaxHeight(), p.time) { quality = p.id; Prefs.quality = p.id } }
        }
    }
    Group(tr("Onde separa")) { EngineRow(quality) }
    Group(tr("Pasta das músicas")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Ico.folder)
            Spacer(Modifier.width(14.dp))
            Line1(Paths.songs.path, Modifier.weight(1f))
            Btn(tr("Abrir pasta"), { runCatching { java.awt.Desktop.getDesktop().open(Paths.songs) } }, icon = Ico.folder)
        }
    }
}

/** The part of this computer that separates, and a button to download the engine ahead of the first song. */
@Composable
private fun EngineRow(quality: String) {
    val engine = SepEngine.location
    var installed by remember(quality) { mutableStateOf(SepEngine.installed && SepEngine.modelsReady(quality)) }
    var busy by remember { mutableStateOf<String?>(null) }
    val cards = Hardware.cards
    val device = Prefs.engineDevice
    val name = when {
        SepEngine.hasNvidia -> cards.firstOrNull { "NVIDIA" in it } ?: tr("Placa de vídeo NVIDIA")
        device != "cpu" && cards.isNotEmpty() -> cards.joinToString(" + ")
        else -> Hardware.processor ?: tr("Processador")
    }
    val why = when {
        SepEngine.hasNvidia || device == "directml" -> tr("Placa de vídeo detectada automaticamente.")
        device == "cpu" -> tr("No processador, que é o mais rápido neste computador.")
        else -> tr("Na primeira música, o Ensaia compara a placa e o processador e fica com o mais rápido.")
    }
    val state = when {
        busy != null -> busy!!
        installed -> tr("Motor pronto.")
        !engine.managed -> tr("Modelos ainda não baixados: são baixados na primeira separação.")
        else -> tr("O motor (até 3 GB, mais 1,6 GB de modelos) é baixado na primeira separação.")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconBadge(Ico.wave)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Line1(name, size = Fs.item, weight = FontWeight.SemiBold)
            Text("$why $state", color = Muted)
        }
        Spacer(Modifier.width(14.dp))
        if (!installed && busy == null && Worker.current == null) Btn(tr("Baixar agora"), {
            busy = Worker.stageLabel("libs")
            thread(isDaemon = true) {
                busy = runCatching {
                    SepEngine.install { stage, f -> busy = "${Worker.stageLabel(stage)}: ${(f * 100).toInt()}%" }
                    SepEngine.downloadModels(quality) { stage, f -> busy = "${Worker.stageLabel(stage)}: ${(f * 100).toInt()}%" }
                }.exceptionOrNull()?.let { tr("Não foi possível baixar: %s", it.message) }
                installed = SepEngine.installed && SepEngine.modelsReady(quality)
            }
        }, icon = Ico.download)
        else if (engine.managed && SepEngine.managedDir.exists()) {
            Btn(tr("Abrir pasta"), { runCatching { java.awt.Desktop.getDesktop().open(SepEngine.managedDir) } }, icon = Ico.folder)
        }
    }
}

@Composable
private fun AudioTab() {
    var output by remember { mutableStateOf(Prefs.output) }
    val devices = remember { AudioOut.devices() }
    var open by remember { mutableStateOf(false) }

    Group(tr("Saída de som")) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(1f)) {
                val w = maxWidth
                Row(
                    Modifier.fillMaxWidth().height(44.dp).well().clickable(remember { MutableInteractionSource() }, indication = null) { open = true }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Line1(output ?: tr("Padrão do Windows"), Modifier.weight(1f), weight = FontWeight.SemiBold)
                    Icon(Ico.down, null, Modifier.size(18.dp), tint = Muted)
                }
                Menu(open, { open = false }, Modifier.width(w)) {
                    (listOf<String?>(null) + devices).forEach { d ->
                        MenuItem(d ?: tr("Padrão do Windows"), if (d == output) Ico.check else Ico.volume) {
                            open = false
                            output = d
                            Prefs.output = d
                            // The open song moves to the new output, stopped where it was.
                            Playback.song?.let { s -> Playback.open(s.id, Playback.queue, Playback.queueName, Playback.engine?.position ?: 0, play = false) }
                        }
                    }
                }
            }
            Btn(tr("Testar"), { AudioOut.test(output) }, icon = Ico.volume, height = 44.dp)
        }
    }

    Group(tr("Modo: o que você toca"), tr("O seu instrumento já abre mudo em todas as músicas, para você tocar no lugar dele.")) {
        var mode by remember { mutableStateOf(Prefs.playMode) }
        PlayMode.entries.chunked(3).forEach { line ->
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                line.forEach { m ->
                    ChoiceCard(tr(m.label), tr(m.text), mode == m, Modifier.weight(1f).fillMaxHeight()) {
                        mode = m
                        Prefs.playMode = m
                        Playback.engine?.params?.applyMode(m)
                        Playback.revision++
                    }
                }
            }
        }
    }

    Group(tr("Ao abrir uma música")) {
        var autoPlay by remember { mutableStateOf(Prefs.autoPlay) }
        Segmented(listOf(true to tr("Tocar automaticamente"), false to tr("Começar pausada")), autoPlay, { autoPlay = it; Prefs.autoPlay = it })
    }

    Group(tr("Contagem antes de começar"), tr("Vale para todas as músicas: o metrônomo conta antes de a música começar do início. Precisa das batidas detectadas.")) {
        var countIn by remember { mutableStateOf(Prefs.countIn) }
        Segmented(listOf(0 to tr("Desligada"), 1 to tr("4 tempos"), 2 to tr("8 tempos")), countIn, { v ->
            countIn = v
            Prefs.countIn = v
            Playback.engine?.let { e -> e.countIn = v; Playback.revision++ }
        })
    }
}

@Composable
private fun PhoneTab() {
    val problem by SyncServer.problem.collectAsState()
    val phones by SyncServer.phones.collectAsState()
    val recent = phones.filterValues { System.currentTimeMillis() - it < 10 * 60_000 }.keys
    Group(tr("Celulares autorizados"), tr("O celular encontra este computador sozinho quando os dois estão no mesmo Wi-Fi. Na primeira vez, este computador pergunta se você permite a conexão.")) {
        problem?.let { Text(it, color = Danger) }
        PairedDevicesList()
        Text(if (recent.isEmpty()) tr("Nenhum celular conectou nos últimos minutos.") else tr("Conectado recentemente: %s", recent.joinToString()), color = Muted)
    }
}

@Composable
private fun LanguageTab() {
    var pick by remember { mutableStateOf(Prefs.language) }
    Group(tr("Idioma")) {
        Segmented(listOf<Pair<Lang?, String>>(null to tr("Automático (%s)", I18n.system.label)) + Lang.entries.map { it to it.label }, pick, { pick = it; I18n.choose(it) })
    }
}

@Composable
private fun AboutTab() {
    Group("Ensaia ${AppInfo.version}") {
        Updates.available.value?.let { r ->
            val dl = Updates.downloading.value
            if (dl != null) {
                Line1(tr("Baixando a versão %s (%d%%)...", r.version, (dl * 100).roundToInt()), color = AccentText)
                Bar(dl, Modifier.width(300.dp))
            } else Btn(tr("Atualizar para a versão %s", r.version), { Updates.install(r) }, icon = Ico.download, kind = Kind.PRIMARY)
        }
        Updates.error.value?.let { Text(it, color = Danger) }
        Text(tr("Achou um problema? Copie as informações para suporte e cole no relato. Elas trazem a versão, o computador e os últimos erros do app, sem nenhuma música nem dado pessoal."), color = Muted)
        var copied by remember { mutableStateOf(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn(if (copied) tr("Copiado") else tr("Copiar informações para suporte"), { Support.copy(); copied = true }, icon = if (copied) Ico.check else Ico.copy)
            Btn(tr("Relatar um problema"), { AppInfo.openIssues() }, icon = Ico.bug)
            Btn(tr("Abrir registro de erros"), { runCatching { java.awt.Desktop.getDesktop().open(Log.file) } }, icon = Ico.file, enabled = Log.file.exists())
        }
    }
}

@Composable
private fun KeysTab() {
    @Composable
    fun keys(title: String, list: List<Pair<String, String>>) = Group(title) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            list.forEach { (k, v) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(150.dp)) {
                        Box(Modifier.height(30.dp).raised(8.dp).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) { Line1(k, weight = FontWeight.SemiBold) }
                    }
                    Line1(v, color = Muted)
                }
            }
        }
    }
    keys(tr("Tocar"), listOf(
        tr("Espaço") to tr("Tocar / pausar"),
        "← / →" to tr("Voltar / avançar 5 segundos"),
        "Home" to tr("Voltar ao começo"),
        "L" to tr("Repetir 4 compassos / tirar o loop"),
        "M" to tr("Ligar / desligar o metrônomo"),
        "PgUp / PgDn" to tr("Música anterior / próxima da setlist"),
    ))
    keys(tr("Faixas"), listOf(
        tr("1 a 7") to tr("Mutar a faixa correspondente"),
        "Shift + 1..7" to tr("Solar a faixa correspondente"),
        "0" to tr("Desmutar e tirar o solo de todas as faixas"),
        "↑ / ↓" to tr("Volume geral"),
        "Ctrl + scroll" to tr("Aproximar ou afastar a linha do tempo"),
    ))
    keys(tr("Janelas"), listOf(
        "P" to tr("Modo palco (Esc sai)"),
        "← / →" to tr("No modo palco: música anterior / próxima"),
        "Ctrl+E" to tr("Exportar"),
    ))
}
