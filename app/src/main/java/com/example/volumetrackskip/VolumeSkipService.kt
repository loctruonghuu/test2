package com.example.volumetrackskip

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.session.MediaSessionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.KeyEvent
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.lang.reflect.Proxy

class VolumeSkipService : Service() {

    private lateinit var audioManager: AudioManager
    private lateinit var mediaSessionManager: MediaSessionManager
    private lateinit var keyWakeLock: PowerManager.WakeLock
    private lateinit var playbackWakeLock: PowerManager.WakeLock
    private val handler = Handler(Looper.getMainLooper())
    
    private var isLongPressTriggered = false
    private var currentKeyCode = 0
    private var downEventTime = 0L
    private val LONG_PRESS_TIMEOUT = 400L

    private val longPressRunnable = Runnable {
        triggerSkipIfMusicActive()
    }

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            super.onPlaybackConfigChanged(configs)
            updatePlaybackWakeLock()
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            HiddenApiBypass.addHiddenApiExemptions("Landroid/media/session/MediaSessionManager;")
        }
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        mediaSessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        keyWakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "VolumeSkip::KeyLock").apply {
            setReferenceCounted(false)
        }
        playbackWakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "VolumeSkip::MusicActiveLock").apply {
            setReferenceCounted(false)
        }

        startMinimalForeground()
        registerVolumeKeyListener()
        audioManager.registerAudioPlaybackCallback(playbackCallback, handler)
        updatePlaybackWakeLock()
    }

    private fun updatePlaybackWakeLock() {
        // Keep a lightweight partial wakelock ONLY while music is actively playing so pocket/face-down never freezes the listener
        if (audioManager.isMusicActive) {
            if (!playbackWakeLock.isHeld) {
                playbackWakeLock.acquire(3 * 60 * 60 * 1000L) // Up to 3 hours per session
            }
        } else {
            if (playbackWakeLock.isHeld) {
                playbackWakeLock.release()
            }
        }
    }

    private fun triggerSkipIfMusicActive() {
        if (!isLongPressTriggered && audioManager.isMusicActive) {
            isLongPressTriggered = true
            vibrateTick()
            when (currentKeyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
                KeyEvent.KEYCODE_VOLUME_DOWN -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            }
        }
    }

    private fun registerVolumeKeyListener() {
        try {
            val listenerClass = Class.forName(
                "android.media.session.MediaSessionManager\$OnVolumeKeyLongPressListener"
            )
            
            val proxy = Proxy.newProxyInstance(
                listenerClass.classLoader,
                arrayOf(listenerClass)
            ) { _, method, args ->
                if (method.name == "onVolumeKeyLongPress" && args != null && args.isNotEmpty()) {
                    val event = args[0] as KeyEvent
                    handleVolumeKeyEvent(event)
                }
                null
            }

            val setListenerMethod = mediaSessionManager.javaClass.getMethod(
                "setOnVolumeKeyLongPressListener",
                listenerClass,
                Handler::class.java
            )
            setListenerMethod.invoke(mediaSessionManager, proxy, handler)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun handleVolumeKeyEvent(event: KeyEvent) {
        if (!keyWakeLock.isHeld) {
            keyWakeLock.acquire(2000L)
        }

        if (!audioManager.isMusicActive) {
            adjustVolumeNormally(event)
            return
        }

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    isLongPressTriggered = false
                    currentKeyCode = event.keyCode
                    downEventTime = SystemClock.uptimeMillis()
                    handler.postDelayed(longPressRunnable, LONG_PRESS_TIMEOUT)
                } else if (!isLongPressTriggered) {
                    val elapsed = SystemClock.uptimeMillis() - downEventTime
                    if (elapsed >= LONG_PRESS_TIMEOUT || event.repeatCount >= 1 || (event.flags and KeyEvent.FLAG_LONG_PRESS) != 0) {
                        handler.removeCallbacks(longPressRunnable)
                        triggerSkipIfMusicActive()
                    }
                }
            }
            KeyEvent.ACTION_UP -> {
                handler.removeCallbacks(longPressRunnable)
                val elapsed = SystemClock.uptimeMillis() - downEventTime
                if (!isLongPressTriggered && elapsed >= LONG_PRESS_TIMEOUT) {
                    triggerSkipIfMusicActive()
                } else if (!isLongPressTriggered) {
                    val direction = if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                        AudioManager.ADJUST_RAISE
                    } else {
                        AudioManager.ADJUST_LOWER
                    }
                    audioManager.adjustSuggestedStreamVolume(
                        direction,
                        AudioManager.STREAM_MUSIC,
                        AudioManager.FLAG_SHOW_UI
                    )
                }
                isLongPressTriggered = false
                if (keyWakeLock.isHeld) {
                    keyWakeLock.release()
                }
            }
        }
    }

    private fun adjustVolumeNormally(event: KeyEvent) {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val direction = if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                AudioManager.ADJUST_RAISE
            } else {
                AudioManager.ADJUST_LOWER
            }
            audioManager.adjustSuggestedStreamVolume(
                direction,
                AudioManager.USE_DEFAULT_STREAM_TYPE,
                AudioManager.FLAG_SHOW_UI
            )
        }
    }

    private fun dispatchMediaKey(keyCode: Int) {
        val eventTime = SystemClock.uptimeMillis()
        val downEvent = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0)
        val upEvent = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0)
        audioManager.dispatchMediaKeyEvent(downEvent)
        audioManager.dispatchMediaKeyEvent(upEvent)
    }

    private fun vibrateTick() {
        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(40)
        }
    }

    private fun startMinimalForeground() {
        val channelId = "vol_skip_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Volume Key Listener",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
                .setContentTitle("Volume Skip v2.0 Active")
                .setContentText("Pocket-ready long-press volume skip")
                .setSmallIcon(android.R.drawable.ic_media_next)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("Volume Skip v2.0 Active")
                .setSmallIcon(android.R.drawable.ic_media_next)
                .build()
        }

        startForeground(1, notification)
    }

    override fun onDestroy() {
        super.onDestroy()
        audioManager.unregisterAudioPlaybackCallback(playbackCallback)
        if (keyWakeLock.isHeld) keyWakeLock.release()
        if (playbackWakeLock.isHeld) playbackWakeLock.release()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
