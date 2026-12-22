package com.ihsenapps.mawquti.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ihsenapps.mawquti.R
import com.ihsenapps.mawquti.data.AdhkarProgress
import com.ihsenapps.mawquti.data.Slot

/** Carte « Notifications » de l'onglet Rappels : adhkar par créneau, et jours blancs. */
@Composable
fun AdhkarNotifSection(a: AdhkarProgress) {
    val pal = LocalPalette.current
    @Composable
    fun toggle(label: String, on: Boolean, enabled: Boolean = true, change: (Boolean) -> Unit) =
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).alpha(if (enabled) 1f else 0.4f), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = q(15f, FontWeight.Bold), color = pal.cardText, modifier = Modifier.weight(1f))
            Switch(
                checked = on, onCheckedChange = change, enabled = enabled,
                colors = SwitchDefaults.colors(checkedTrackColor = pal.current.first(), checkedThumbColor = pal.currentText),
            )
        }
    toggle(stringResource(R.string.all_reminders), a.allOn, change = a::putAllOn)
    Text(stringResource(R.string.notif_hint), style = q(13f, FontWeight.Medium), color = pal.cardTextMuted, modifier = Modifier.padding(bottom = 4.dp))
    // créneaux grisés (pas masqués) quand les notifications sont coupées
    for (slot in Slot.entries) toggle(stringResource(slot.label), a.slotSwitch(slot), enabled = a.allOn) { a.putSlotOn(slot, it) }
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(pal.cardTextMuted.copy(alpha = 0.2f)))
    toggle(stringResource(R.string.white_days), a.whiteOn, change = a::putWhiteOn)
    Text(stringResource(R.string.white_hint), style = q(13f, FontWeight.Medium), color = pal.cardTextMuted)
}
