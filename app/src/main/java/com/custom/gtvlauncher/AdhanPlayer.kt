package com.custom.gtvlauncher

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Environment
import android.os.Handler
import android.os.Looper
import java.io.File

class AdhanPlayer(private val context: Context) {

    private var mediaPlayer: MediaPlayer? = null
    private var fallbackRingtone: Ringtone? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var onCompleteCallback: (() -> Unit)? = null

    private val makkahStreams = listOf(
        "https://www.islamcan.com/audio/adhan/azan2.mp3",
        "https://cdn.aladhan.com/audio/adhans/a1.mp3"
    )

    private val madinahStreams = listOf(
        "https://www.islamcan.com/audio/adhan/azan1.mp3",
        "https://cdn.aladhan.com/audio/adhans/a2.mp3"
    )

    fun isPlaying(): Boolean {
        return try {
            mediaPlayer?.isPlaying == true || fallbackRingtone?.isPlaying == true
        } catch (_: Exception) {
            false
        }
    }

    fun play(mode: String, onFinished: () -> Unit) {
        stop()
        if (mode == "off") {
            onFinished()
            return
        }
        onCompleteCallback = onFinished

        // 1. Check optional local offline file in /sdcard/Download/
        val localFile = findLocalAdhanFile(mode)
        if (localFile != null) {
            if (tryPlayLocalFile(localFile)) return
        }

        // 2. Check optional bundled raw resource (res/raw/adhan_makkah or adhan_madinah)
        val rawName = if (mode == "madinah") "adhan_madinah" else "adhan_makkah"
        val rawResId = context.resources.getIdentifier(rawName, "raw", context.packageName)
        if (rawResId != 0) {
            if (tryPlayRawResource(rawResId)) return
        }

        // 3. Try online streams for Makkah or Madinah with automatic fallback
        val urls = if (mode == "madinah") madinahStreams else makkahStreams
        tryPlayUrlList(urls, 0)
    }

    private fun findLocalAdhanFile(mode: String): File? {
        val fileName = if (mode == "madinah") "adhan_madinah.mp3" else "adhan_makkah.mp3"
        val candidates = listOf(
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), fileName),
            File("/sdcard/Download/$fileName"),
            File(context.getExternalFilesDir(null), fileName)
        )
        return candidates.firstOrNull { it.exists() && it.canRead() && it.length() > 4096 }
    }

    private fun buildAudioAttributes(): AudioAttributes {
        return AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
    }

    private fun tryPlayLocalFile(file: File): Boolean {
        return try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(buildAudioAttributes())
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stop()
                    onCompleteCallback?.invoke()
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    playFallbackTone()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = mp
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun tryPlayRawResource(resId: Int): Boolean {
        return try {
            val afd = context.resources.openRawResourceFd(resId) ?: return false
            val mp = MediaPlayer().apply {
                setAudioAttributes(buildAudioAttributes())
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                setOnCompletionListener {
                    stop()
                    onCompleteCallback?.invoke()
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    playFallbackTone()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = mp
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun tryPlayUrlList(urls: List<String>, index: Int) {
        if (index >= urls.size) {
            playFallbackTone()
            return
        }
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(buildAudioAttributes())
                setDataSource(urls[index])
                setOnPreparedListener { player ->
                    try {
                        player.start()
                    } catch (_: Exception) {
                        tryPlayUrlList(urls, index + 1)
                    }
                }
                setOnCompletionListener {
                    stop()
                    onCompleteCallback?.invoke()
                }
                setOnErrorListener { _, _, _ ->
                    releaseMediaPlayer()
                    tryPlayUrlList(urls, index + 1)
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        } catch (_: Exception) {
            releaseMediaPlayer()
            tryPlayUrlList(urls, index + 1)
        }
    }

    private fun playFallbackTone() {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            val rt = RingtoneManager.getRingtone(context, uri)
            fallbackRingtone = rt
            rt?.play()
            mainHandler.postDelayed({
                try {
                    fallbackRingtone?.stop()
                } catch (_: Exception) {
                }
            }, 6000)
        } catch (_: Exception) {
        }
    }

    private fun releaseMediaPlayer() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    fun stop() {
        releaseMediaPlayer()
        try {
            fallbackRingtone?.stop()
        } catch (_: Exception) {
        }
        fallbackRingtone = null
    }
}
