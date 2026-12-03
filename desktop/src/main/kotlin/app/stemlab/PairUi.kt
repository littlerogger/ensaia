package app.stemlab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date

/** Window shown over the app while a phone waits for permission to sync. */
@Composable
fun PairRequestDialog() {
    val pending by Devices.pending.collectAsState()
    val r = pending.firstOrNull() ?: return
    Modal(tr("Conectar um celular"), { Devices.decide(r.id, false) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.PhoneAndroid, null, Modifier.size(28.dp), tint = Accent)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(r.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(tr("no endereço %s", r.address), fontSize = 12.sp, color = Muted)
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(tr("Este celular quer ver sua biblioteca, baixar músicas e sincronizar setlists e configurações."), color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))
        Text(tr("Confira se o celular mostra o mesmo código:"), fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        Text(
            r.code.toCharArray().joinToString("  "),
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Panel).padding(vertical = 12.dp),
            fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Accent, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Pill(tr("Recusar"), { Devices.decide(r.id, false) }, icon = Icons.Rounded.Close)
            Spacer(Modifier.width(8.dp))
            Pill(tr("Permitir"), { Devices.decide(r.id, true) }, icon = Icons.Rounded.Check, primary = true)
        }
    }
}

private fun seenFmt() = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT, I18n.locale)

/** List of allowed phones for the Settings screen. */
@Composable
fun PairedDevicesList() {
    val list by Devices.approved.collectAsState()
    if (list.isEmpty()) {
        Text(tr("Nenhum celular conectado ainda. Abra o Ensaia no celular, no mesmo Wi-Fi, e toque no nome deste computador."),
            Modifier.width(720.dp), color = Muted, fontSize = 13.sp)
        return
    }
    list.forEach { d ->
        Row(
            Modifier.width(720.dp).padding(vertical = 3.dp).clip(RoundedCornerShape(10.dp)).background(CardBg).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.PhoneAndroid, null, Modifier.size(20.dp), tint = Accent)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(d.name, fontSize = 14.sp)
                Text(tr("Último contato: %s", if (d.lastSeen > 0) seenFmt().format(Date(d.lastSeen)) else "–"), fontSize = 12.sp, color = Muted)
            }
            Pill(tr("Remover"), { Devices.remove(d.id) }, icon = Icons.Rounded.Delete)
        }
    }
}
