package com.example.volumetrackskip

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
    private lateinit var wakeLock: PowerManager.WakeLock
    private lateinit var handlerThread: HandlerThread
    private lateinit var bgHandler: Handler

    // Keep strong reference so garbage collector never drops the Binder proxy
    private var listenerProxy: Any? = null

    // Prevents skipping multiple songs during a single continuous hold
    private var hasSkippedOnCurrentHold = false

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            // Re-assert listener registration whenever screen turns off or on
            registerVolumeKeyListener()
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            HiddenApiBypass.addHiddenApiExemptions("Landroid/media/session/MediaSessionManager;")
        }
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        mediaSessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager

        handlerThread = HandlerThread("VolumeSkipThread").apply { start() }
        bgHandler = Handler(handlerThread.looper)

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "VolumeSkip::WakeLock").apply {
            setReferenceCounted(false)
        }

        startMinimalForeground()
        registerVolumeKeyListener()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        registerReceiver(screenStateReceiver, filter)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startMinimalForeground()
        registerVolumeKeyListener()
        return START_STICKY
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        registerVolumeKeyListener()
    }

    private fun logEvent(msg: String) {
        try {
            val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
            getSharedPreferences("vol_skip_prefs", Context.MODE_PRIVATE)
                .edit()
                .putString("last_event", "[$time] $msg")
                .commit()
        } catch (_: Exception) {}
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
                        handleVolumeLongPress(event)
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
            logEvent("v5.0 Listener Active")
        } catch (e: Exception) {
            logEvent("Register Error: ${e.message}")
        }
    }

    private fun handleVolumeLongPress(event: KeyEvent) {
        // Acquire 3-second CPU WakeLock immediately so screen-off processing completes
        try {
            wakeLock.acquire(3000L)
        } catch (_: Exception) {}

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                // In AOSP MediaSessionService, onVolumeKeyLongPress is ONLY called AFTER
                // the user has already held the key for ViewConfiguration.getLongPressTimeout()!
                // The very first event delivered here has repeatCount == 0.
                if (event.repeatCount == 0) {
                    hasSkippedOnCurrentHold = false
                }

                if (!hasSkippedOnCurrentHold) {
                    if (isMusicPlayingOrActive()) {
                        hasSkippedOnCurrentHold = true
                        vibrateFeedback()
                        skipTrack(event.keyCode)
                    } else {
                        // Music is not playing: perform standard volume adjustment on hold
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
                        logEvent("Long-press (No music playing -> volume adjusted)")
                    }
                }
            }
            KeyEvent.ACTION_UP -> {
                // Reset hold state as soon as the physical button is released
                hasSkippedOnCurrentHold = false
            }
        }
    }

    private fun isMusicPlayingOrActive(): Boolean {
        if (audioManager.isMusicActive) return true
        for (controller in getActiveMediaControllers()) {
            val state = controller.playbackState?.state
            if (state == PlaybackState.STATE_PLAYING ||
                state == PlaybackState.STATE_BUFFERING ||
                state == PlaybackState.STATE_FAST_FORWARDING ||
                state == PlaybackState.STATE_SKIPPING_TO_NEXT ||
                state == PlaybackState.STATE_SKIPPING_TO_PREVIOUS) {
                return true
            }
        }
        return false
    }

    private fun getActiveMediaControllers(): List<MediaController> {
        try {
            val cn = ComponentName(this, VolumeSkipService::class.java)
            val list = mediaSessionManager.getActiveSessions(cn)
            if (list.isNotEmpty()) return list
        } catch (_: Exception) {}
        try {
            return mediaSessionManager.getActiveSessions(null)
        } catch (_: Exception) {}
        return emptyList()
    }

    private fun skipTrack(volumeKeyCode: Int) {
        val isNext = (volumeKeyCode == KeyEvent.KEYCODE_VOLUME_UP)
        val mediaKeyCode = if (isNext) KeyEvent.KEYCODE_MEDIA_NEXT else KeyEvent.KEYCODE_MEDIA_PREVIOUS
        var usedController = false

        // Method 1: Direct MediaController command (works even in deep sleep / screen off)
        val controllers = getActiveMediaControllers()
        for (controller in controllers) {
            val state = controller.playbackState?.state
            if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
                if (isNext) {
                    controller.transportControls.skipToNext()
                } else {
                    controller.transportControls.skipToPrevious()
                }
                usedController = true
                break
            }
        }

        // Method 2: Universal AudioManager MediaKeyEvent fallback
        if (!usedController) {
            val now = SystemClock.uptimeMillis()
            val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, mediaKeyCode, 0)
            val up = KeyEvent(now, now, KeyEvent.ACTION_UP, mediaKeyCode, 0)
            audioManager.dispatchMediaKeyEvent(down)
            audioManager.dispatchMediaKeyEvent(up)
        }

        logEvent("SKIPPED ${if (isNext) "NEXT" else "PREV"} (DirectController=$usedController)")
    }

    private fun vibrateFeedback() {
        try {
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .build()
                vibrator.vibrate(
                    VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE),
                    attrs
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(60)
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
                .setContentTitle("Volume Skip v5.0 Active")
                .setContentText("AOSP Instant Long-Press Skip Ready")
                .setSmallIcon(android.R.drawable.ic_media_next)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("Volume Skip v5.0 Active")
                .setSmallIcon(android.R.drawable.ic_media_next)
                .build()
        }

        startForeground(1, notification)
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(screenStateReceiver)
        } catch (_: Exception) {}
        if (wakeLock.isHeld) wakeLock.release()
        handlerThread.quitSafely()
    }

    override fun onBind(intent: Intent?): IBinder? {
        if (intent?.action == "android.service.notification.NotificationListenerService") {
            return super.onBind(intent)
        }
        return null
    }
}
