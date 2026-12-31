package com.voicemix.app.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Local playback engine. Routing is to a physical Android output device;
 * it does not create a virtual microphone or inject into another app's AudioRecord.
 */
class VoiceMixAudioEngine(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val players = CopyOnWriteArrayList<MediaPlayer>()
    @Volatile var masterGain: Float = 0.7f
        private set
    @Volatile var overlayMode: Boolean = true
        private set
    @Volatile private var preferredDeviceId: Int? = null
    private val focusListener = AudioManager.OnAudioFocusChangeListener { }

    fun outputDevices(): List<AudioDeviceInfo> =
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()

    fun setPreferredOutput(deviceId: Int?) {
        preferredDeviceId = deviceId
    }

    fun setMasterGain(value: Float) {
        masterGain = value.coerceIn(0f, 1f)
        players.forEach { player ->
            runCatching { player.setVolume(masterGain, masterGain) }
        }
    }

    fun setOverlayMode(enabled: Boolean) {
        overlayMode = enabled
        if (enabled) runCatching { audioManager.abandonAudioFocus(focusListener) }
    }

    fun play(uri: Uri): Boolean {
        if (!overlayMode) runCatching {
            audioManager.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        }
        return runCatching {
            val player = MediaPlayer()
            player.setOnPreparedListener { prepared ->
                prepared.setVolume(masterGain, masterGain)
                preferredDeviceId?.let { id ->
                    outputDevices().firstOrNull { it.id == id }?.let { device ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            prepared.setPreferredDevice(device)
                        }
                    }
                }
                prepared.start()
            }
            player.setOnCompletionListener {
                players.remove(it)
                runCatching { it.release() }
            }
            player.setOnErrorListener { failed, _, _ ->
                players.remove(failed)
                runCatching { failed.release() }
                true
            }
            player.setDataSource(appContext, uri)
            players.add(player)
            player.prepareAsync()
            true
        }.getOrDefault(false)
    }

    fun pauseAll() { players.forEach { runCatching { if (it.isPlaying) it.pause() } } }

    fun resumeAll() { players.forEach { runCatching { if (!it.isPlaying) it.start() } } }

    fun stopAll() {
        players.forEach { player ->
            runCatching { player.stop() }
            runCatching { player.release() }
        }
        players.clear()
    }

    fun release() {
        stopAll()
        runCatching { audioManager.abandonAudioFocus(focusListener) }
    }
}