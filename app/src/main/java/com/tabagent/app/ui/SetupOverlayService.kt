package com.tabagent.app.ui

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

/**
 * Live-Overlay Setup Wizard Pill that floats on top of Realme Settings
 * to guide Restricted Settings -> Accessibility -> Battery Whitelist.
 */
class SetupOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var pillView: TextView? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundCompat()
        if (Settings.canDrawOverlays(this)) {
            showGuidePill()
        } else {
            stopSelf()
        }
    }

    private fun startForegroundCompat() {
        val channelId = "tabagent_setup_wizard"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(channelId, "Setup Wizard", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val notif = Notification.Builder(this, channelId)
            .setContentTitle("TabAgent Setup Guide Active")
            .setContentText("Tap the floating pill to dismiss.")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
        startForeground(101, notif)
    }

    private fun showGuidePill() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val tv = TextView(this).apply {
            text = "TabAgent Setup: Tap ⋮ top-right → Allow restricted settings → Enable TabAgent Core (Tap here to close)"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#E60284C7"))
            setPadding(32, 20, 32, 20)
            textSize = 14f
            setOnClickListener { stopSelf() }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 120
        }
        pillView = tv
        windowManager?.addView(tv, params)
    }

    override fun onDestroy() {
        pillView?.let { windowManager?.removeView(it) }
        pillView = null
        super.onDestroy()
    }
}
