package com.ihsenapps.mawquti.ui

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ihsenapps.mawquti.R
import com.ihsenapps.mawquti.alarm.Sounds
import com.ihsenapps.mawquti.data.Sound
import com.ihsenapps.mawquti.data.SoundKind

/** Libellé court d'un son, pour la ligne des réglages. */
@Composable
fun soundLabel(s: Sound): String = when (s.kind) {
    SoundKind.None -> stringResource(R.string.snd_vibrate)
    SoundKind.Default -> stringResource(R.string.snd_default)
    SoundKind.Builtin -> stringResource(R.string.snd_builtin)
    SoundKind.Tone, SoundKind.File -> s.name ?: "—"
}

/**
 * Page de choix d'un son. `kinds` : les choix proposés ; `toneType` : sonneries proposées par Android ;
 * `base` : nom du fichier copié dans l'appli ; `usage`/`volume` : pour l'écoute d'essai.
 */
@Composable
fun SoundPicker(
    current: Sound, kinds: List<SoundKind>, toneType: Int, base: String, usage: Int, volume: Float,
    onPick: (Sound) -> Unit,
) {
    val pal = LocalPalette.current
    val ctx = LocalContext.current
    var playing by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { Sounds.stopPreview() } }

    val tone = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        @Suppress("DEPRECATION")
        val uri = r.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI) ?: return@rememberLauncherForActivityResult
        onPick(Sound(SoundKind.Tone, uri.toString(), Sounds.toneName(ctx, uri)))
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) Sounds.importFile(ctx, uri, base)?.let(onPick)
    }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(pal.card)
            .border(1.dp, pal.cardBorder, RoundedCornerShape(22.dp)).padding(8.dp),
    ) {
        for (k in kinds) {
            val on = current.kind == k
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                    Sounds.stopPreview(); playing = false
                    when (k) {
                        SoundKind.Tone -> tone.launch(
                            Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, toneType)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, if (current.kind == SoundKind.Tone) Uri.parse(current.uri) else null),
                        )
                        SoundKind.File -> file.launch(arrayOf("audio/*"))
                        else -> onPick(Sound(k))
                    }
                }.padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(
                            when (k) {
                                SoundKind.None -> R.string.snd_vibrate; SoundKind.Default -> R.string.snd_default
                                SoundKind.Builtin -> R.string.snd_builtin; SoundKind.Tone -> R.string.snd_tone; SoundKind.File -> R.string.snd_file
                            },
                        ),
                        style = q(15f, FontWeight.Bold), color = pal.cardText,
                    )
                    // sonnerie ou fichier choisi : son nom
                    if (on && (k == SoundKind.Tone || k == SoundKind.File)) {
                        Text(current.name ?: "—", style = q(13f, FontWeight.Medium), color = pal.cardTextMuted)
                    }
                }
                if (on) Icon(Icons.Check, null, tint = pal.accent, modifier = Modifier.size(22.dp))
            }
        }
    }
    if (current.kind != SoundKind.None) {
        Spacer(Modifier.height(14.dp))
        PillButton(stringResource(if (playing) R.string.stop else R.string.listen)) {
            if (playing) { Sounds.stopPreview(); playing = false }
            else { playing = true; Sounds.preview(ctx, current, usage, volume) { playing = false } }
        }
    }
}
