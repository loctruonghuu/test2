package com.example.volumetrackskip

import android.annotation.SuppressLint
import android.app.Activity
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
            textSize = 15f
            setPadding(0, 0, 0, 32)
        }
        val batteryButton = Button(this).apply { text = "1. Allow Screen-Off Wake (Unrestricted Battery)" }
        val startButton = Button(this).apply { text = "2. Start / Restart Volume Skip v3.0" }
        val refreshButton = Button(this).apply { text = "Re-check Status" }

        layout.addView(statusText)
        layout.addView(batteryButton)
        layout.addView(startButton)
        layout.addView(refreshButton)
        setContentView(layout)

        fun updateStatus() {
            val granted = checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val ignoringBattery = pm.isIgnoringBatteryOptimizations(packageName)

            if (granted) {
                val batteryMsg = if (ignoringBattery) {
                    "Battery: Unrestricted (Screen-Off Ready)"
                } else {
                    "Battery: Restricted (Tap Button 1 so Screen-Off works!)"
                }
                statusText.text = "ADB Permission Granted!\n$batteryMsg\n\nTap 'Start / Restart Volume Skip v3.0' below."
                startButton.isEnabled = true
            } else {
                statusText.text = "Missing ADB Permission.\n\nRun this command once via ADB or Shizuku:\n\n" +
                    "adb shell pm grant com.example.volumetrackskip $PERMISSION"
                startButton.isEnabled = false
            }
        }

        batteryButton.setOnClickListener {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        }

        startButton.setOnClickListener {
            val serviceIntent = Intent(this, VolumeSkipService::class.java)
            stopService(serviceIntent)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            statusText.text = "Service v3.0 (Screen-Off Lock Fix) is running!\n\nPlay music, lock your screen, and hold Volume Up or Volume Down."
        }

        refreshButton.setOnClickListener {
            updateStatus()
        }

        updateStatus()
    }
}
