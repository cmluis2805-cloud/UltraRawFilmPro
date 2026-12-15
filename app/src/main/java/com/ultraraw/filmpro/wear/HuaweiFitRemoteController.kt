package com.ultraraw.filmpro.wear

import android.content.Context
import android.content.Intent
import android.media.session.MediaSession
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.widget.Toast

class HuaweiFitRemoteController(
    private val context: Context,
    private val onCapture: () -> Unit,
    private val onNextLens: () -> Unit,
    private val onToggleTimer: () -> Unit
) {
    private var mediaSession: MediaSession? = null

    fun start() {
        if (mediaSession != null) return
        try {
            mediaSession = MediaSession(context, "UltraRawFilmPro_HuaweiWatch").apply {
                setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
                setCallback(object : MediaSession.Callback() {
                    override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                        val keyEvent = mediaButtonIntent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
                        if (keyEvent != null && keyEvent.action == KeyEvent.ACTION_DOWN) {
                            when (keyEvent.keyCode) {
                                KeyEvent.KEYCODE_VOLUME_UP,
                                KeyEvent.KEYCODE_VOLUME_DOWN,
                                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                                    Handler(Looper.getMainLooper()).post {
                                        Toast.makeText(context, "Reloj Remoto Activo: Huawei Watch Fit 3", Toast.LENGTH_SHORT).show()
                                        onCapture()
                                    }
                                    return true
                                }
                                KeyEvent.KEYCODE_MEDIA_NEXT -> {
                                    Handler(Looper.getMainLooper()).post {
                                        Toast.makeText(context, "Huawei Watch: Cambiando lente", Toast.LENGTH_SHORT).show()
                                        onNextLens()
                                    }
                                    return true
                                }
                                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                                    Handler(Looper.getMainLooper()).post {
                                        Toast.makeText(context, "Huawei Watch: Cambiando temporizador", Toast.LENGTH_SHORT).show()
                                        onToggleTimer()
                                    }
                                    return true
                                }
                            }
                        }
                        return super.onMediaButtonEvent(mediaButtonIntent)
                    }
                })
                isActive = true
            }
        } catch (_: Throwable) {}
    }

    fun stop() {
        try {
            mediaSession?.isActive = false
            mediaSession?.release()
            mediaSession = null
        } catch (_: Throwable) {}
    }
}

/**
 * Interfaz preparada para futuras extensiones con Huawei Wear Engine SDK.
 */
interface HuaweiWatchBridge {
    fun connectWearEngine()
    fun sendCommandToWatch(command: String)
}
