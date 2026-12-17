package app.stemlab

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.shape.CircleShape
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    BackHandler(onBack = onClose)
    var usePc by remember { mutableStateOf(Prefs.usePc(ctx)) }
    var chosen by remember { mutableStateOf(Prefs.pc(ctx)) }
    var found by remember { mutableStateOf<List<Remote.Pc>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }

    // Keep looking for computers while this screen is open in computer mode.
    LaunchedEffect(usePc) {
        while (usePc) {
            found = withContext(Dispatchers.IO) { runCatching { Remote.discover() }.getOrDefault(emptyList()) }
            searched = true
            delay(2500)
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.KeyboardArrowLeft, tr("Voltar"), Modifier.size(32.dp), tint = Color.White)
            }
            Text(tr("Configurações"), Modifier.padding(start = 6.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        var autoPlay by remember { mutableStateOf(Prefs.autoPlay(ctx)) }
        Text(
            tr("Ao abrir uma música"), Modifier.padding(start = 24.dp, top = 28.dp, bottom = 6.dp),
            fontSize = 13.sp, color = Muted, fontWeight = FontWeight.Medium,
        )
        ChoiceCard(Icons.Rounded.PlayArrow, tr("Tocar automaticamente"), tr("A música começa assim que abre."), selected = autoPlay) {
            autoPlay = true; Prefs.setAutoPlay(ctx, true)
        }
        ChoiceCard(Icons.Rounded.Pause, tr("Começar pausada"), tr("A música abre parada e você dá o play."), selected = !autoPlay) {
            autoPlay = false; Prefs.setAutoPlay(ctx, false)
        }

        Text(
            tr("Contagem antes de começar"), Modifier.padding(start = 24.dp, top = 28.dp, bottom = 6.dp),
            fontSize = 13.sp, color = Muted, fontWeight = FontWeight.Medium,
        )
        Text(
            tr("Vale para todas as músicas: o metrônomo conta antes de a música começar do início. Precisa das batidas detectadas."),
            Modifier.padding(horizontal = 24.dp), fontSize = 14.sp, color = Muted.copy(alpha = 0.8f), lineHeight = 19.sp,
        )
        var countIn by remember { mutableStateOf(Prefs.countIn(ctx)) }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp).height(44.dp)
                .clip(RoundedCornerShape(12.dp)).background(LaneBg).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(0 to tr("Desligada"), 1 to tr("4 tempos"), 2 to tr("8 tempos")).forEach { (v, l) ->
                val on = countIn == v
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(9.dp))
                        .background(if (on) Color.White else Color.Transparent)
                        .clickable {
                            countIn = v
                            Prefs.setCountIn(ctx, v)
                            // The open song follows right away.
                            Playback.engine?.countIn = v
                        },
                    contentAlignment = Alignment.Center,
                ) { Text(l, color = if (on) Bg else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
            }
        }
        var mode by remember { mutableStateOf(Prefs.playMode(ctx)) }
        Text(
            tr("Modo: o que você toca"), Modifier.padding(start = 24.dp, top = 28.dp, bottom = 6.dp),
            fontSize = 13.sp, color = Muted, fontWeight = FontWeight.Medium,
        )
        PlayMode.entries.forEach { m ->
            ChoiceCard(
                when (m) {
                    PlayMode.ALL -> Icons.Rounded.GraphicEq
                    PlayMode.SINGER -> Icons.Rounded.Mic
                    PlayMode.KEYS -> Icons.Rounded.Piano
                    else -> Icons.Rounded.MusicNote
                }, m.label, m.text, selected = mode == m,
            ) {
                mode = m
                Prefs.setPlayMode(ctx, m)
                Playback.playMode = m
                Playback.engine?.params?.applyMode(m)
            }
        }
        Text(
            tr("Onde separar as faixas"), Modifier.padding(start = 24.dp, top = 28.dp, bottom = 6.dp),
            fontSize = 13.sp, color = Muted, fontWeight = FontWeight.Medium,
        )
        ChoiceCard(
            Icons.Rounded.PhoneAndroid, tr("Celular"), tr("4 faixas. Funciona em qualquer lugar, mas é mais lento."),
            selected = !usePc,
        ) { usePc = false; Prefs.setUsePc(ctx, false) }
        ChoiceCard(
            Icons.Rounded.Computer, tr("Computador"),
            tr("O Ensaia do PC separa até 7 faixas, bem mais rápido. A música chega aqui sozinha quando termina. Precisa do PC ligado no mesmo Wi-Fi."),
            selected = usePc,
        ) { usePc = true; Prefs.setUsePc(ctx, true) }

        if (!usePc) {
            var phoneQuality by remember { mutableStateOf(Prefs.phoneQuality(ctx)) }
            var phoneBackend by remember { mutableStateOf(Prefs.phoneBackend(ctx)) }
            val benchStage = BenchmarkRunner.stage.value
            val liveResults = BenchmarkRunner.results.value
            val benchWarning = BenchmarkRunner.warning.value
            var savedResults by remember { mutableStateOf(BenchmarkRunner.decodeResults(Prefs.lastBenchRaw(ctx))) }
            var nnapiFailed by remember { mutableStateOf(Prefs.nnapiFailed(ctx)) }

            LaunchedEffect(benchStage) {
                if (benchStage == null) {
                    phoneBackend = Prefs.phoneBackend(ctx)
                    savedResults = BenchmarkRunner.decodeResults(Prefs.lastBenchRaw(ctx))
                    nnapiFailed = Prefs.nnapiFailed(ctx)
                }
            }

            Text(
                tr("Qualidade no celular"), Modifier.padding(start = 24.dp, top = 28.dp, bottom = 6.dp),
                fontSize = 13.sp, color = Muted, fontWeight = FontWeight.Medium,
            )
            Segmented(listOf("max" to tr("Máxima"), "fast" to tr("Rápida")), phoneQuality) {
                phoneQuality = it; Prefs.setPhoneQuality(ctx, it)
            }
            Text(
                if (phoneQuality == "fast") tr("4 faixas, cerca de 20% mais rápida, com diferença quase imperceptível.")
                else tr("4 faixas (voz, bateria, baixo e outros) com o melhor resultado do celular."),
                Modifier.padding(horizontal = 24.dp), fontSize = 13.sp, color = Muted, lineHeight = 18.sp,
            )

            Text(
                tr("Aceleração no celular"), Modifier.padding(start = 24.dp, top = 24.dp, bottom = 6.dp),
                fontSize = 13.sp, color = Muted, fontWeight = FontWeight.Medium,
            )
            Segmented(
                listOf(
                    Separator.BACKEND_CPU to "CPU",
                    Separator.BACKEND_XNNPACK to "XNNPACK",
                    Separator.BACKEND_NNAPI to "NNAPI",
                ),
                phoneBackend,
            ) {
                phoneBackend = it
                Prefs.setPhoneBackend(ctx, it)
            }
            Text(
                when (phoneBackend) {
                    Separator.BACKEND_NNAPI -> tr("Usa GPU/NPU do celular em FP16 (mesma qualidade). Pode ser muito mais rápido em Snapdragon/Dimensity; se o aparelho não suportar, volta para CPU.")
                    Separator.BACKEND_XNNPACK -> tr("Usa instruções otimizadas ARM NEON/FP16 na CPU (mesma qualidade).")
                    else -> tr("Usa os núcleos rápidos da CPU com afinidade automática (padrão seguro).")
                },
                Modifier.padding(horizontal = 24.dp), fontSize = 13.sp, color = Muted, lineHeight = 18.sp,
            )
            if (phoneBackend == Separator.BACKEND_NNAPI && nnapiFailed) {
                Text(
                    tr("Aviso: no último teste, o driver NNAPI deste aparelho falhou. Se der erro ao separar, use CPU ou XNNPACK."),
                    Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
                    fontSize = 12.sp,
                    color = Color(0xFFFFB74D),
                    lineHeight = 17.sp,
                )
            }
            Row(
                Modifier.padding(horizontal = 24.dp, vertical = 12.dp).fillMaxWidth().heightIn(min = 46.dp)
                    .clip(RoundedCornerShape(12.dp)).background(if (benchStage != null) Panel else Accent.copy(alpha = 0.16f))
                    .border(1.dp, if (benchStage != null) Track else Accent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .then(
                        if (benchStage == null) {
                            Modifier.clickable {
                                BenchmarkRunner.start(ctx) { best ->
                                    if (best != null) phoneBackend = best
                                }
                            }
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (benchStage != null) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = Accent, strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        benchStage,
                        Modifier.weight(1f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        tr("Cancelar"),
                        Modifier.clip(RoundedCornerShape(8.dp))
                            .clickable { BenchmarkRunner.cancel() }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Accent,
                    )
                } else {
                    Icon(Icons.Rounded.Speed, null, Modifier.size(18.dp), tint = Accent)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Testar velocidade e escolher o melhor"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Accent)
                }
            }
            if (benchWarning != null) {
                Text(
                    benchWarning,
                    Modifier.padding(horizontal = 24.dp, vertical = 2.dp),
                    fontSize = 12.sp,
                    color = Color(0xFFFFB74D),
                    lineHeight = 17.sp,
                )
            }
            val displayResults = if (liveResults.isNotEmpty()) liveResults else savedResults
            if (displayResults.isNotEmpty()) {
                val summary = BenchmarkRunner.formatSummary(displayResults)
                val line = when {
                    benchStage != null && liveResults.isNotEmpty() -> tr("Parcial por trecho: %s", summary)
                    liveResults.isNotEmpty() -> tr("Resultado por trecho: %s (mais rápido selecionado)", summary)
                    else -> tr("Último teste por trecho: %s", summary)
                }
                Text(
                    line,
                    Modifier.padding(horizontal = 24.dp),
                    fontSize = 12.sp,
                    color = Accent,
                    lineHeight = 17.sp,
                )
            }
        }
        if (usePc) {
            var quality by remember { mutableStateOf(Prefs.pcQuality(ctx)) }
            Text(
                tr("Qualidade no computador"), Modifier.padding(start = 24.dp, top = 28.dp, bottom = 6.dp),
                fontSize = 13.sp, color = Muted, fontWeight = FontWeight.Medium,
            )
            Segmented(
                listOf("max" to tr("Máxima"), "balanced" to tr("Equilibrada"), "fast" to tr("Rápida")), quality,
            ) { quality = it; Prefs.setPcQuality(ctx, it) }
            Text(
                when (quality) {
                    "balanced" -> tr("7 faixas, quase igual à máxima e cerca de 40% mais rápida.")
                    "fast" -> tr("6 faixas (a voz não é dividida em principal e backing), cerca de 60% mais rápida.")
                    else -> tr("7 faixas com o melhor resultado.")
                },
                Modifier.padding(horizontal = 24.dp), fontSize = 13.sp, color = Muted, lineHeight = 18.sp,
            )
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr("Computadores na rede"), Modifier.weight(1f), fontSize = 16.sp, color = Muted)
                CircularProgressIndicator(Modifier.size(18.dp), color = Muted, strokeWidth = 2.dp)
            }
            // The chosen computer stays listed even when it is not answering right now.
            val rows = found + listOfNotNull(chosen?.takeIf { c -> found.none { it.host == c.host } })
            if (rows.isEmpty()) {
                Text(
                    if (searched) tr("Nenhum computador encontrado. Abra o Ensaia no PC e confira se o celular está no mesmo Wi-Fi.") else tr("Procurando…"),
                    Modifier.padding(horizontal = 24.dp, vertical = 8.dp), fontSize = 15.sp, color = Muted,
                )
            }
            rows.forEach { pc ->
                val online = found.any { it.host == pc.host }
                val isChosen = chosen?.host == pc.host
                Row(
                    Modifier.fillMaxWidth().clickable { chosen = pc; Prefs.setPc(ctx, pc) }
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(54.dp).clip(RoundedCornerShape(12.dp)).background(Panel),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Computer, null, Modifier.size(30.dp), tint = if (online) Color.White else Muted) }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(pc.name, fontSize = 17.sp, color = if (online) Color.White else Muted)
                        Text(
                            if (online) tr("Disponível · %s", pc.host) else tr("Sem resposta · %s", pc.host),
                            fontSize = 14.sp, color = if (online) Accent else Muted,
                        )
                    }
                    if (isChosen) Icon(Icons.Rounded.Check, tr("Selecionado"), tint = Accent)
                }
            }
            if (chosen == null && rows.isNotEmpty()) {
                Text(
                    tr("Toque no computador que deve fazer a separação."),
                    Modifier.padding(horizontal = 24.dp, vertical = 8.dp), fontSize = 15.sp, color = Muted,
                )
            }
            Text(
                tr("Se o computador não responder na hora de separar, o app avisa e faz a separação no celular. As músicas e setlists do PC aparecem na biblioteca mesmo no modo Celular."),
                Modifier.padding(horizontal = 24.dp, vertical = 16.dp), fontSize = 14.sp, color = Muted.copy(alpha = 0.8f),
            )
        }

        Text(
            tr("Idioma"), Modifier.padding(start = 24.dp, top = 28.dp, bottom = 6.dp),
            fontSize = 13.sp, color = Muted, fontWeight = FontWeight.Medium,
        )
        (listOf<Lang?>(null) + Lang.entries).forEach { l ->
            Row(
                Modifier.fillMaxWidth().clickable { I18n.choose(ctx, l) }.padding(horizontal = 24.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(l?.label ?: tr("Automático (%s)", I18n.system.label), Modifier.weight(1f), fontSize = 16.sp)
                if (I18n.chosen == l) Icon(Icons.Rounded.Check, null, tint = Accent)
            }
        }

        Text(
            tr("Sobre e suporte"), Modifier.padding(start = 24.dp, top = 28.dp, bottom = 6.dp),
            fontSize = 13.sp, color = Muted, fontWeight = FontWeight.Medium,
        )
        Text(tr("Ensaia %s · versão de teste", AppInfo.version), Modifier.padding(horizontal = 24.dp), fontSize = 16.sp)
        Text(
            tr("Achou um problema? Copie as informações para suporte e cole no relato. Elas trazem a versão, o celular e os últimos erros do app, sem nenhuma música nem dado pessoal."),
            Modifier.padding(horizontal = 24.dp, vertical = 8.dp), fontSize = 14.sp, color = Muted,
        )
        var copied by remember { mutableStateOf(false) }
        SupportRow(Icons.Rounded.ContentCopy, if (copied) tr("Copiado") else tr("Copiar informações para suporte")) {
            Support.copy(ctx); copied = true
        }
        SupportRow(Icons.Rounded.BugReport, tr("Relatar um problema")) { AppInfo.openIssues(ctx) }
        Updates.available.value?.let { r ->
            val dl = Updates.downloading.value
            SupportRow(
                Icons.Rounded.SystemUpdate,
                if (dl == null) tr("Atualizar para a versão %s", r.version) else tr("Baixando a versão %s… %d%%", r.version, (dl * 100).toInt()),
            ) { Updates.install(ctx, r) }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SupportRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = Accent)
        Spacer(Modifier.width(14.dp))
        Text(text, fontSize = 16.sp)
    }
}

/** A row of options where exactly one is selected, like a mixer switch. */
@Composable
private fun Segmented(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).height(44.dp)
            .clip(RoundedCornerShape(12.dp)).background(LaneBg).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (v, l) ->
            val on = v == selected
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(9.dp))
                    .background(if (on) Color.White else Color.Transparent).clickable { onSelect(v) },
                contentAlignment = Alignment.Center,
            ) { Text(l, color = if (on) Bg else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
        }
    }
}

/** One option of a choice: a flat row with a radio mark, like the rest of the studio screens. */
@Composable
private fun ChoiceCard(icon: ImageVector, title: String, text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .drawBehind { drawLine(Hairline, Offset(72.dp.toPx(), size.height), Offset(size.width - 24.dp.toPx(), size.height), 1f) }
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(26.dp), tint = if (selected) Color.White else Muted)
        Spacer(Modifier.width(22.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = if (selected) Color.White else Color(0xFFC9CDD2))
            Text(text, fontSize = 13.sp, color = Muted, lineHeight = 18.sp)
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier.size(22.dp).clip(CircleShape).border(2.dp, if (selected) Accent else Track, CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (selected) Box(Modifier.size(11.dp).clip(CircleShape).background(Accent)) }
    }
}
