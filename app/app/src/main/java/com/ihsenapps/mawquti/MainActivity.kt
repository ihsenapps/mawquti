package com.ihsenapps.mawquti

import android.Manifest
import android.annotation.SuppressLint
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ihsenapps.mawquti.alarm.AdhanService
import com.ihsenapps.mawquti.alarm.NextAlarm
import com.ihsenapps.mawquti.alarm.Notifs
import com.ihsenapps.mawquti.alarm.Scheduler
import com.ihsenapps.mawquti.calc.Prayer
import com.ihsenapps.mawquti.data.AlAzanImport
import com.ihsenapps.mawquti.data.AppSettings
import com.ihsenapps.mawquti.data.Prefs
import com.ihsenapps.mawquti.ui.AlarmUi
import com.ihsenapps.mawquti.ui.App
import com.ihsenapps.mawquti.ui.Perm
import com.ihsenapps.mawquti.ui.Perms

class MainActivity : ComponentActivity() {
    private companion object { const val EXTRA_TAB = "tab" }

    private var settings by mutableStateOf(AppSettings())
    private var message by mutableStateOf<String?>(null)
    private var next by mutableStateOf<NextAlarm?>(null)
    private var perms by mutableStateOf(Perms())
    /** Créneau à ouvrir dans le lecteur (appui sur une notification d'adhkar). */
    private var openSlot by mutableStateOf<com.ihsenapps.mawquti.data.Slot?>(null)

    private fun readSlot(i: Intent?) {
        i?.getStringExtra(com.ihsenapps.mawquti.alarm.AdhkarAlarm.EXTRA_SLOT)?.let { n ->
            openSlot = com.ihsenapps.mawquti.data.Slot.entries.firstOrNull { it.name == n }
            i.removeExtra(com.ihsenapps.mawquti.alarm.AdhkarAlarm.EXTRA_SLOT)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readSlot(intent)
    }

    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        message = try {
            val text = contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
            val root = runCatching { org.json.JSONObject(text) }.getOrNull()
            if (root?.optString("app") == "mawquti") update(Prefs.fromJson(root.getJSONObject("settings")))
            else update(AlAzanImport.parse(text, settings))
            getString(R.string.imported) + (settings.cityName?.let { " · $it" } ?: "")
        } catch (e: AlAzanImport.Invalid) {
            getString(e.res, e.arg)
        } catch (e: Exception) {
            getString(R.string.read_error)
        }
    }

    private var locateCb: ((Pair<Double, Double>?) -> Unit)? = null
    private val askLocation = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) findLocation() else deliver(null)
    }

    /** precise : position exacte (plan du quartier) ; sinon approximative (heures de prière). */
    private fun locate(precise: Boolean, cb: (Pair<Double, Double>?) -> Unit) {
        locateCb = cb
        val perm = if (precise) Manifest.permission.ACCESS_FINE_LOCATION else Manifest.permission.ACCESS_COARSE_LOCATION
        if (checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) findLocation()
        else askLocation.launch(if (precise) arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION) else arrayOf(perm))
    }

    private fun deliver(l: Location?) {
        locateCb?.invoke(l?.let { it.latitude to it.longitude }); locateCb = null
    }

    /** Position approximative (réseau) : largement assez précise pour les heures de prière. */
    @SuppressLint("MissingPermission")
    private fun findLocation() {
        val lm = getSystemService(LocationManager::class.java)
        val enabled = lm.getProviders(true)
        val order = buildList {
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER); add(LocationManager.GPS_PROVIDER)
        }
        val provider = order.firstOrNull { it in enabled }
        val last = enabled.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        if (provider == null) { deliver(last); return }
        // une position récente (moins de 10 min) suffit
        if (last != null && System.currentTimeMillis() - last.time < 10 * 60_000) { deliver(last); return }
        // sans services Google, seul le GPS répond, parfois lentement : on attend jusqu'à 2 min
        stopLocating()
        val listener = LocationListener { l -> stopLocating(); deliver(l) }
        val timeout = Runnable { stopLocating(); deliver(last) }
        locating = listener to timeout
        for (p in listOf(provider, LocationManager.GPS_PROVIDER).distinct().filter { it in enabled }) {
            lm.requestLocationUpdates(p, 1000L, 0f, listener, mainLooper)
        }
        handler.postDelayed(timeout, 120_000)
    }

    private val handler by lazy { android.os.Handler(mainLooper) }
    /** Recherche de position en cours : écouteur et minuterie d'abandon. */
    private var locating: Pair<LocationListener, Runnable>? = null

    private fun stopLocating() {
        val (listener, timeout) = locating ?: return
        locating = null
        getSystemService(LocationManager::class.java).removeUpdates(listener)
        handler.removeCallbacks(timeout)
    }

    private val exportFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@registerForActivityResult
        message = try {
            val o = org.json.JSONObject().put("app", "mawquti").put("version", 1).put("settings", Prefs.toJson(settings))
            contentResolver.openOutputStream(uri, "wt")!!.bufferedWriter().use { it.write(o.toString(2)) }
            getString(R.string.exported)
        } catch (e: Exception) {
            getString(R.string.write_error)
        }
    }

    private fun reset() {
        getSharedPreferences("alarm_state", MODE_PRIVATE).edit().clear().apply()
        update(AppSettings())
        message = getString(R.string.erased)
    }

    private val askNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    private fun update(s: AppSettings) {
        val langChanged = s.language != settings.language
        settings = s
        Prefs.save(this, s)
        next = Scheduler.schedule(this, s)
        com.ihsenapps.mawquti.alarm.AdhkarAlarm.schedule(this)
        com.ihsenapps.mawquti.widget.PrayerWidget.update(this)
        if (langChanged) { Notifs.channels(this); restartInSettings() }
    }

    /**
     * Nouvelle langue : on relance l'écran, ouvert sur les Réglages.
     * (recreate() laissait des bandes opaques à la place des barres système transparentes)
     */
    private fun restartInSettings() {
        // une tâche neuve (l'activité est en singleTask : sinon elle serait réutilisée puis fermée)
        startActivity(
            Intent(this, MainActivity::class.java).putExtra(EXTRA_TAB, com.ihsenapps.mawquti.ui.Tab.Settings.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        @Suppress("DEPRECATION") overridePendingTransition(0, 0)
    }

    override fun attachBaseContext(base: android.content.Context) = super.attachBaseContext(com.ihsenapps.mawquti.ui.Lang.wrap(base))

    private fun refresh() {
        val nm = getSystemService(NotificationManager::class.java)
        perms = Perms(
            notifications = Build.VERSION.SDK_INT < 33 ||
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
            fullScreen = Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent(),
            exact = Scheduler.canScheduleExact(this),
        )
        next = Scheduler.schedule(this, settings)
        com.ihsenapps.mawquti.alarm.DuaScheduler.schedule(this)
        com.ihsenapps.mawquti.alarm.AdhkarAlarm.schedule(this)
        com.ihsenapps.mawquti.widget.PrayerWidget.update(this)
    }

    private fun fix(p: Perm) {
        val pkg = Uri.parse("package:$packageName")
        val intent = when (p) {
            Perm.Notifications ->
                if (Build.VERSION.SDK_INT >= 33 && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                } else if (Build.VERSION.SDK_INT >= 33) {
                    askNotif.launch(Manifest.permission.POST_NOTIFICATIONS); return
                } else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            Perm.FullScreen -> Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg)
            Perm.Exact -> Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg)
        }
        runCatching { startActivity(intent) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Barres système transparentes, icônes claires : le ciel est toujours assez foncé en haut.
        // (après super.onCreate : sinon, après recreate() au changement de langue, des bandes apparaissent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        settings = Prefs.load(this)
        Notifs.channels(this)
        if (!settings.calc.isComplete) Thread { com.ihsenapps.mawquti.data.Geo.load(applicationContext) }.start() // villes prêtes plus vite
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        readSlot(intent)
        setContent {
            App(
                settings = settings,
                onSettings = ::update,
                onImport = { pickFile.launch(arrayOf("application/json", "application/octet-stream", "text/plain", "*/*")) },
                message = message,
                onMessageShown = { message = null },
                alarmUi = AlarmUi(
                    next = next, perms = perms, onFix = ::fix,
                    onTest = { AdhanService.start(this, next?.prayer ?: Prayer.Dhuhr, System.currentTimeMillis()) },
                ),
                locate = ::locate,
                onExport = { exportFile.launch("mawquti-reglages-${java.time.LocalDate.now()}.json") },
                onReset = ::reset,
                openSlot = openSlot,
                onSlotOpened = { openSlot = null },
                startTab = com.ihsenapps.mawquti.ui.Tab.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_TAB) } ?: com.ihsenapps.mawquti.ui.Tab.Prayers,
            )
        }
    }

    /** Pendant l'adhan, un bouton de volume l'arrête aussi quand l'appli est ouverte. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) && AdhanService.playing.value != null) {
            AdhanService.stop(this); return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    /** L'appli quitte l'écran : on n'attend plus le GPS (batterie), on garde la dernière position connue. */
    override fun onStop() {
        locating?.second?.run()
        super.onStop()
    }

    override fun onDestroy() {
        stopLocating(); locateCb = null
        super.onDestroy()
    }
}
