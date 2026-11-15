package com.example.volumetrackskip

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import org.lsposed.hiddenapibypass.HiddenApiBypass

class MainActivity : Activity() {

    private val PERMISSION = "android.permission.SET_VOLUME_KEY_LONG_PRESS_LISTENER"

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
        val startButton = Button(this).apply { text = "Start Volume Skip Service" }
        val refreshButton = Button(this).apply { text = "Re-check Permission" }

        layout.addView(statusText)
        layout.addView(startButton)
        layout.addView(refreshButton)
        setContentView(layout)

        fun updateStatus() {
            val granted = checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                statusText.text = "Permission Granted!\n\nTap below to start the Volume Skip background listener (No Accessibility service used)."
                startButton.isEnabled = true
            } else {
                statusText.text = "Missing ADB Permission.\n\nRun this command once via ADB or Shizuku:\n\n" +
                    "adb shell pm grant com.example.volumetrackskip $PERMISSION"
                startButton.isEnabled = false
            }
        }

        startButton.setOnClickListener {
            val serviceIntent = Intent(this, VolumeSkipService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            statusText.text = "Service is running!\n\nLock your screen and play music. Long-press Volume Up for Next Track, or Volume Down for Previous Track."
        }

        refreshButton.setOnClickListener {
            updateStatus()
        }

        updateStatus()
    }
}
