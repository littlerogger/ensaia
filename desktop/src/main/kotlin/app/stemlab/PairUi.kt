package app.stemlab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Date

/** Icon on a soft cyan square, for the rows of the settings and dialogs. */
@Composable
fun IconBadge(icon: ImageVector) {
    Box(Modifier.size(44.dp).background(AccentSoft, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp), tint = Accent)
    }
}

/** Window shown over the app while a phone waits for permission to sync. */
@Composable
fun PairRequestDialog() {
    val pending by Devices.pending.collectAsState()
    val r = pending.firstOrNull() ?: return
    Modal(tr("Conectar um celular"), { Devices.decide(r.id, false) }, footer = {
        Btn(tr("Recusar"), { Devices.decide(r.id, false) })
        Btn(tr("Permitir"), { Devices.decide(r.id, true) }, icon = Ico.check, kind = Kind.PRIMARY)
    }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Ico.phone)
            Spacer(Modifier.width(14.dp))
            Column {
                Line1(r.name, size = Fs.item, weight = FontWeight.SemiBold)
                Line1(tr("no endereço %s", r.address), color = Muted)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(tr("Este celular quer ver sua biblioteca, baixar músicas e sincronizar setlists e configurações."), color = Muted)
        Spacer(Modifier.height(16.dp))
        Text(tr("Confira se o celular mostra o mesmo código:"))
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().height(76.dp).well(14.dp), horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            r.code.forEach { Text("$it", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = AccentText) }
        }
    }
}

private fun seenFmt() = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT, I18n.locale)

/** List of allowed phones for the Settings screen. */
@Composable
fun PairedDevicesList() {
    val list by Devices.approved.collectAsState()
    if (list.isEmpty()) {
        Text(tr("Nenhum celular conectado ainda. Abra o Ensaia no celular, no mesmo Wi-Fi, e toque no nome deste computador."), color = Muted)
        return
    }
    list.forEach { d ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Ico.phone)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Line1(d.name, size = Fs.item, weight = FontWeight.SemiBold)
                Line1(tr("Último contato: %s", if (d.lastSeen > 0) seenFmt().format(Date(d.lastSeen)) else "–"), color = Muted)
            }
            Btn(tr("Remover"), { Devices.remove(d.id) }, icon = Ico.trash)
        }
    }
}
