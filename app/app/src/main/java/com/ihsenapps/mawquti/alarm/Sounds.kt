package com.ihsenapps.mawquti.alarm

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.util.Log
import com.ihsenapps.mawquti.R
import com.ihsenapps.mawquti.data.AdhanStream
import com.ihsenapps.mawquti.data.Sound
import com.ihsenapps.mawquti.data.SoundKind
import java.io.File

/** Lecture des sons choisis : adhan, son de la notification de prière, écoute d'essai. */
object Sounds {
    fun usage(s: AdhanStream) = when (s) {
        AdhanStream.Alarm -> AudioAttributes.USAGE_ALARM
        AdhanStream.Ring -> AudioAttributes.USAGE_NOTIFICATION_RINGTONE
        AdhanStream.Media -> AudioAttributes.USAGE_MEDIA
    }

    /**
     * Prépare un lecteur pour ce son (sans le démarrer), ou null s'il n'y a rien à jouer.
     * Fichier introuvable (réglages importés d'un autre téléphone…) : `fallback`.
     */
    fun player(ctx: Context, sound: Sound, usage: Int, fallback: Sound? = null): MediaPlayer? {
        val mp = MediaPlayer()
        mp.setAudioAttributes(
            AudioAttributes.Builder().setUsage(usage)
                .setContentType(if (usage == AudioAttributes.USAGE_NOTIFICATION) AudioAttributes.CONTENT_TYPE_SONIFICATION else AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        val ok = runCatching {
            when (sound.kind) {
                SoundKind.None -> false
                SoundKind.Builtin -> {
                    ctx.resources.openRawResourceFd(R.raw.adhan_takbir).use { mp.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                    true
                }
                SoundKind.Default -> { mp.setDataSource(ctx, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)); true }
                SoundKind.Tone -> { mp.setDataSource(ctx, Uri.parse(sound.uri)); true }
                SoundKind.File -> {
                    val f = sound.uri?.let(::File)
                    if (f != null && f.exists()) { mp.setDataSource(f.path); true } else false
                }
            }
        }.getOrElse { Log.w("Mawquti", "son illisible : $sound", it); false }
        if (!ok) {
            mp.release()
            return if (fallback != null && fallback != sound) player(ctx, fallback, usage) else null
        }
        return runCatching { mp.prepare(); mp }.getOrElse { Log.w("Mawquti", "son illisible : $sound", it); mp.release(); null }
    }

    /**
     * Son de la notification de prière (au plus 10 s), joué par l'appli au volume des notifications.
     * Rien en mode « Ne pas déranger » ; le mode silencieux coupe déjà ce volume.
     */
    fun playNotification(ctx: Context, sound: Sound, done: () -> Unit = {}) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (sound.kind == SoundKind.None || nm.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL) { done(); return }
        val mp = player(ctx, sound, AudioAttributes.USAGE_NOTIFICATION, fallback = Sound(SoundKind.Default)) ?: run { done(); return }
        var finished = false
        fun end() {
            if (finished) return
            finished = true
            runCatching { mp.stop() }; mp.release(); done()
        }
        mp.setOnCompletionListener { end() }
        mp.setOnErrorListener { _, _, _ -> end(); true }
        mp.start()
        Handler(Looper.getMainLooper()).postDelayed({ end() }, 9_500)
    }

    // ---- écoute d'essai (réglages)
    private var preview: MediaPlayer? = null

    fun previewing() = preview != null

    fun preview(ctx: Context, sound: Sound, usage: Int, volume: Float = 1f, onEnd: () -> Unit) {
        stopPreview()
        val mp = player(ctx, sound, usage) ?: run { onEnd(); return }
        preview = mp
        mp.setVolume(volume, volume)
        mp.setOnCompletionListener { stopPreview(); onEnd() }
        mp.start()
    }

    fun stopPreview() {
        preview?.let { runCatching { it.stop() }; it.release() }
        preview = null
    }

    /** Copie un fichier audio choisi dans l'appli (il reste utilisable si l'original disparaît). */
    fun importFile(ctx: Context, uri: Uri, base: String): Sound? = runCatching {
        val cr = ctx.contentResolver
        val name = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: "audio"
        val dir = File(ctx.filesDir, "sounds").apply { mkdirs() }
        // un seul fichier par usage : l'ancien est remplacé
        dir.listFiles()?.filter { it.name.startsWith("$base.") }?.forEach { it.delete() }
        val ext = name.substringAfterLast('.', "audio").take(5)
        val f = File(dir, "$base.$ext")
        cr.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
        Sound(SoundKind.File, f.path, name)
    }.getOrElse { Log.w("Mawquti", "import du son impossible", it); null }

    fun toneName(ctx: Context, uri: Uri): String =
        runCatching { RingtoneManager.getRingtone(ctx, uri)?.getTitle(ctx) }.getOrNull() ?: "—"
}
