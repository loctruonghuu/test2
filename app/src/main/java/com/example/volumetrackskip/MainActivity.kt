package com.example.volumetrackskip

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import org.lsposed.hiddenapibypass.HiddenApiBypass

class MainActivity : Activity() {

    private val PERMISSION = "android.permission.SET_VOLUME_KEY_LONG_PRESS_LISTENER"

    @SuppressLint("BatteryLife")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            HiddenApiBypass.addHiddenApiExemptions("Landroid/media/session/MediaSessionManager;")
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 64)
        }

        val statusText = TextView(this).apply {
            textSize = 14f
            setPadding(0, 0, 0, 32)
        }
        val batteryButton = Button(this).apply { text = "1. Allow Unrestricted Battery" }
        val notifListenerButton = Button(this).apply { text = "2. Allow Direct MediaSession Control (Optional)" }
        val startButton = Button(this).apply { text = "3. Start / Restart Volume Skip v4.0" }
        val refreshButton = Button(this).apply { text = "Re-check Status & Last Key Event" }

        layout.addView(statusText)
        layout.addView(batteryButton)
        layout.addView(notifListenerButton)
        layout.addView(startButton)
        layout.addView(refreshButton)
        setContentView(layout)

        fun isNotificationServiceEnabled(): Boolean {
            val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            return flat != null && flat.contains(packageName)
        }

        fun updateStatus() {
            val granted = checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val ignoringBattery = pm.isIgnoringBatteryOptimizations(packageName)
            val notifGranted = isNotificationServiceEnabled()

            val prefs = getSharedPreferences("vol_skip_prefs", Context.MODE_PRIVATE)
            val lastLog = prefs.getString("last_event", "No volume press detected yet.")

            val adbStatus = if (granted) "GRANTED" else "MISSING (Run ADB command)"
            val batStatus = if (ignoringBattery) "Unrestricted" else "Restricted (Tap Button 1)"
            val mediaStatus = if (notifGranted) "Direct MediaController Active" else "Fallback AudioManager (Tap Button 2 for Direct Control)"

            statusText.text = "v4.0 Diagnostics:\n" +
                "• ADB Listener Permission: $adbStatus\n" +
                "• Battery Mode: $batStatus\n" +
                "• Control Mode: $mediaStatus\n\n" +
                "Last Event Log:\n$lastLog"

            startButton.isEnabled = granted
        }

        batteryButton.setOnClickListener {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        }

        notifListenerButton.setOnClickListener {
            startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
        }

        startButton.setOnClickListener {
            val serviceIntent = Intent(this, VolumeSkipService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            updateStatus()
        }

        refreshButton.setOnClickListener {
            updateStatus()
        }

        updateStatus()
    }
}
