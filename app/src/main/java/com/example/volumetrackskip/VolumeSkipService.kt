package com.example.volumetrackskip

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.service.notification.NotificationListenerService
import android.view.KeyEvent
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.lang.reflect.Proxy
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class VolumeSkipService : NotificationListenerService() {

    private lateinit var audioManager: AudioManager
    private lateinit var mediaSessionManager: MediaSessionManager
    private lateinit var serviceWakeLock: PowerManager.WakeLock
    private lateinit var handlerThread: HandlerThread
    private lateinit var bgHandler: Handler

    // Strong reference so GC never collects our dynamic proxy when screen is off!
    private var listenerProxy: Any? = null

    private var isLongPressTriggered = false
    private var currentKeyCode = 0
    private var downEventTime = 0L
    private val LONG_PRESS_TIMEOUT = 350L

    private val longPressRunnable = Runnable {
        executeSkip(currentKeyCode, "Timer-350ms")
    }

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            HiddenApiBypass.addHiddenApiExemptions("Landroid/media/session/MediaSessionManager;")
        }
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        mediaSessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager

        handlerThread = HandlerThread("VolumeSkipKeyThread").apply { start() }
        bgHandler = Handler(handlerThread.looper)

        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        serviceWakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "VolumeSkip::ScreenOffListenerLock"
        ).apply {
            setReferenceCounted(false)
            acquire()
        }

        startMinimalForeground()
        registerVolumeKeyListener()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startMinimalForeground()
        registerVolumeKeyListener()
        return START_STICKY
    }

    private fun logEvent(msg: String) {
        try {
            val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
            getSharedPreferences("vol_skip_prefs", Context.MODE_PRIVATE)
                .edit()
                .putString("last_event", "[$time] $msg")
                .apply()
        } catch (_: Exception) {}
    }

    private fun isAnyMediaPlaying(): Boolean {
        if (audioManager.isMusicActive) return true
        // Fallback check via active MediaSessions in case AudioManager reports false during screen-off offload
        val controllers = getActiveControllersSafe()
        for (controller in controllers) {
            val state = controller.playbackState?.state
            if (state == PlaybackState.STATE_PLAYING ||
                state == PlaybackState.STATE_BUFFERING ||
                state == PlaybackState.STATE_FAST_FORWARDING) {
                return true
            }
        }
        return false
    }

    private fun getActiveControllersSafe(): List<MediaController> {
        try {
            val cn = ComponentName(this, VolumeSkipService::class.java)
            return mediaSessionManager.getActiveSessions(cn)
        } catch (_: SecurityException) {
            // If NotificationListener is not enabled, try null ComponentName (works if MEDIA_CONTENT_CONTROL is granted via ADB)
            try {
                return mediaSessionManager.getActiveSessions(null)
            } catch (_: Exception) {}
        } catch (_: Exception) {}
        return emptyList()
    }

    private fun executeSkip(keyCode: Int, triggerSource: String) {
        if (isLongPressTriggered) return
        isLongPressTriggered = true
        vibrateTick()

        val isNext = (keyCode == KeyEvent.KEYCODE_VOLUME_UP)
        val mediaKey = if (isNext) KeyEvent.KEYCODE_MEDIA_NEXT else KeyEvent.KEYCODE_MEDIA_PREVIOUS
        var dispatchedViaController = false

        // 1. Direct MediaController skip (Most reliable when screen is off/locked)
        val controllers = getActiveControllersSafe()
        for (controller in controllers) {
            val state = controller.playbackState?.state
            if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
                if (isNext) {
                    controller.transportControls.skipToNext()
                } else {
                    controller.transportControls.skipToPrevious()
                }
                dispatchedViaController = true
                break
            }
        }

        // 2. Also send standard MediaKeyEvent via AudioManager as universal fallback
        if (!dispatchedViaController) {
            dispatchMediaKey(mediaKey)
        }

        logEvent("Skipped (${if (isNext) "NEXT" else "PREV"}) via $triggerSource (Controller=$dispatchedViaController)")
    }

    private fun registerVolumeKeyListener() {
        try {
            val listenerClass = Class.forName(
                "android.media.session.MediaSessionManager\$OnVolumeKeyLongPressListener"
            )

            if (listenerProxy == null) {
                listenerProxy = Proxy.newProxyInstance(
                    listenerClass.classLoader,
                    arrayOf(listenerClass)
                ) { _, method, args ->
                    if (method.name == "onVolumeKeyLongPress" && args != null && args.isNotEmpty()) {
                        val event = args[0] as KeyEvent
                        handleVolumeKeyEvent(event)
                    }
                    null
                }
            }

            val setListenerMethod = mediaSessionManager.javaClass.getMethod(
                "setOnVolumeKeyLongPressListener",
                listenerClass,
                Handler::class.java
            )
            setListenerMethod.invoke(mediaSessionManager, listenerProxy, bgHandler)
            logEvent("Listener registered on bgHandler")
        } catch (e: Exception) {
            logEvent("Register error: ${e.message}")
        }
    }

    private fun handleVolumeKeyEvent(event: KeyEvent) {
        // Wake CPU for 3 seconds on any hardware volume event while screen is off
        try {
            if (!serviceWakeLock.isHeld) {
                serviceWakeLock.acquire(3000L)
            }
        } catch (_: Exception) {}

        val playing = isAnyMediaPlaying()
        if (!playing) {
            adjustVolumeNormally(event)
            logEvent("Vol press (Music not active -> normal volume)")
            return
        }

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                currentKeyCode = event.keyCode
                // When screen is off, some devices ONLY invoke onVolumeKeyLongPress once repeatCount >= 1
                if (event.repeatCount > 0 || (event.flags and KeyEvent.FLAG_LONG_PRESS) != 0) {
                    bgHandler.removeCallbacks(longPressRunnable)
                    executeSkip(event.keyCode, "Repeat-${event.repeatCount}")
                } else if (event.repeatCount == 0) {
                    isLongPressTriggered = false
                    downEventTime = SystemClock.uptimeMillis()
                    bgHandler.removeCallbacks(longPressRunnable)
                    bgHandler.postDelayed(longPressRunnable, LONG_PRESS_TIMEOUT)
                }
            }
            KeyEvent.ACTION_UP -> {
                bgHandler.removeCallbacks(longPressRunnable)
                val elapsed = if (downEventTime > 0L) SystemClock.uptimeMillis() - downEventTime else 0L

                if (!isLongPressTriggered && elapsed >= LONG_PRESS_TIMEOUT) {
                    executeSkip(event.keyCode, "ActionUp-${elapsed}ms")
                } else if (!isLongPressTriggered) {
                    // Short press: change volume by 1 step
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
                    logEvent("Short press (${elapsed}ms) -> Adjusted volume")
                }
                isLongPressTriggered = false
                downEventTime = 0L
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
                AudioManager.STREAM_MUSIC,
                AudioManager.FLAG_SHOW_UI
            )
        }
    }

    private fun dispatchMediaKey(keyCode: Int) {
        val eventTime = SystemClock.uptimeMillis()
        val downEvent = KeyEvent(
            eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0, 0,
            -1, 0, KeyEvent.FLAG_FROM_SYSTEM
        )
        val upEvent = KeyEvent(
            eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0, 0,
            -1, 0, KeyEvent.FLAG_FROM_SYSTEM
        )
        audioManager.dispatchMediaKeyEvent(downEvent)
        audioManager.dispatchMediaKeyEvent(upEvent)
    }

    private fun vibrateTick() {
        try {
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .build()
                vibrator.vibrate(
                    VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE),
                    attrs
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(50)
            }
        } catch (_: Exception) {}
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
                .setContentTitle("Volume Skip v4.0 Active")
                .setContentText("Screen-off direct media skip active")
                .setSmallIcon(android.R.drawable.ic_media_next)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("Volume Skip v4.0 Active")
                .setSmallIcon(android.R.drawable.ic_media_next)
                .build()
        }

        startForeground(1, notification)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (serviceWakeLock.isHeld) serviceWakeLock.release()
        handlerThread.quitSafely()
    }

    override fun onBind(intent: Intent?): IBinder? {
        if (intent?.action == "android.service.notification.NotificationListenerService") {
            return super.onBind(intent)
        }
        return null
    }
}
