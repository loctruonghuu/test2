package com.example.volumetrackskip

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.session.MediaSessionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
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
    private lateinit var serviceWakeLock: PowerManager.WakeLock
    private lateinit var handlerThread: HandlerThread
    private lateinit var bgHandler: Handler
    
    private var isLongPressTriggered = false
    private var currentKeyCode = 0
    private var downEventTime = 0L
    private val LONG_PRESS_TIMEOUT = 350L

    private val longPressRunnable = Runnable {
        triggerSkipIfMusicActive()
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF,
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT -> {
                    // Re-assert listener registration immediately when screen locks/turns off
                    registerVolumeKeyListener()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            HiddenApiBypass.addHiddenApiExemptions("Landroid/media/session/MediaSessionManager;")
        }
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        mediaSessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        
        // Dedicated high-priority background thread for key events when screen is off
        handlerThread = HandlerThread("VolumeSkipKeyThread").apply { start() }
        bgHandler = Handler(handlerThread.looper)

        // Hold partial wakelock so the CPU never drops hardware key callbacks while screen is locked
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

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenReceiver, filter)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        registerVolumeKeyListener()
        return START_STICKY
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
            // Null first then re-register on dedicated bgHandler to reclaim priority on screen-off
            setListenerMethod.invoke(mediaSessionManager, null, null)
            setListenerMethod.invoke(mediaSessionManager, proxy, bgHandler)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun handleVolumeKeyEvent(event: KeyEvent) {
        if (!audioManager.isMusicActive) {
            adjustVolumeNormally(event)
            return
        }

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                currentKeyCode = event.keyCode
                // Note: Android's MediaSessionService only invokes onVolumeKeyLongPress AFTER
                // the system's internal long-press threshold, OR from repeatCount == 0 depending on OEM.
                if (event.repeatCount == 0 && (event.flags and KeyEvent.FLAG_LONG_PRESS) == 0) {
                    isLongPressTriggered = false
                    downEventTime = SystemClock.uptimeMillis()
                    bgHandler.removeCallbacks(longPressRunnable)
                    bgHandler.postDelayed(longPressRunnable, LONG_PRESS_TIMEOUT)
                } else if (!isLongPressTriggered) {
                    // Screen-off OEMs often fire onVolumeKeyLongPress only once repeatCount >= 1 or FLAG_LONG_PRESS is set
                    bgHandler.removeCallbacks(longPressRunnable)
                    triggerSkipIfMusicActive()
                }
            }
            KeyEvent.ACTION_UP -> {
                bgHandler.removeCallbacks(longPressRunnable)
                val elapsed = SystemClock.uptimeMillis() - downEventTime
                if (!isLongPressTriggered && elapsed >= LONG_PRESS_TIMEOUT && downEventTime > 0L) {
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
                        0
                    )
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
                AudioManager.USE_DEFAULT_STREAM_TYPE,
                0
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
        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(50)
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
                .setContentTitle("Volume Skip v3.0 Active")
                .setContentText("Screen-off & lockscreen volume skip active")
                .setSmallIcon(android.R.drawable.ic_media_next)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("Volume Skip v3.0 Active")
                .setSmallIcon(android.R.drawable.ic_media_next)
                .build()
        }

        startForeground(1, notification)
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: Exception) {}
        if (serviceWakeLock.isHeld) serviceWakeLock.release()
        handlerThread.quitSafely()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
