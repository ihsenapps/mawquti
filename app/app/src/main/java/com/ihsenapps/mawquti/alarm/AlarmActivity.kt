package com.ihsenapps.mawquti.alarm

import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ihsenapps.mawquti.ui.LocalPalette
import com.ihsenapps.mawquti.ui.MawqutiTheme
import com.ihsenapps.mawquti.ui.Phase
import com.ihsenapps.mawquti.ui.PrayerAr
import com.ihsenapps.mawquti.ui.Lang
import com.ihsenapps.mawquti.ui.prayerName
import com.ihsenapps.mawquti.ui.isArabicUi
import com.ihsenapps.mawquti.R
import androidx.compose.ui.res.stringResource
import com.ihsenapps.mawquti.ui.SkyBackground
import com.ihsenapps.mawquti.ui.ar
import com.ihsenapps.mawquti.ui.fmt
import com.ihsenapps.mawquti.ui.q

/** Écran plein écran pendant l'adhan, même téléphone verrouillé. */
class AlarmActivity : ComponentActivity() {
    override fun attachBaseContext(base: android.content.Context) = super.attachBaseContext(Lang.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            val playing by AdhanService.playing.collectAsState()
            LaunchedEffect(playing) { if (playing == null) finish() }
            val (p, time) = playing ?: return@setContent
            MawqutiTheme(dark = true) {
                val pal = LocalPalette.current
                SkyBackground(Phase.Night, dark = true) {
                    Column(
                        Modifier.fillMaxSize().padding(30.dp),
                        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(stringResource(R.string.its_time_for), style = q(14f, FontWeight.Bold), color = pal.onSky.copy(alpha = 0.85f))
                        Text(PrayerAr.getValue(p), style = ar(64f, FontWeight.Bold), color = pal.onSky)
                        if (!isArabicUi()) Text(prayerName(p), style = q(30f, FontWeight.Bold), color = pal.onSky)
                        Text(fmt(time.toDouble()), style = q(22f, FontWeight.Medium), color = pal.onSky.copy(alpha = 0.85f))
                        Spacer(Modifier.height(60.dp))
                        Text(
                            stringResource(R.string.stop), style = q(20f, FontWeight.Bold), color = pal.currentText,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(pal.current))
                                .clickable { AdhanService.stop(this@AlarmActivity) }
                                .padding(horizontal = 46.dp, vertical = 16.dp),
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(stringResource(R.string.or_volume), style = q(13f, FontWeight.Medium), color = pal.onSky.copy(alpha = 0.7f))
                    }
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            AdhanService.stop(this); return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
