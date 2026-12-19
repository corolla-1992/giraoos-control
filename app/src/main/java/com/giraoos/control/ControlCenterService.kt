package com.giraoos.control

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.IBinder
import android.provider.MediaStore
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

class ControlCenterService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var triggerZone: View
    private var ccOverlay: View? = null
    private var isTorchOn = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForegroundNotification()
        addTopRightTrigger()
    }

    private fun startForegroundNotification() {
        val channelId = "giraoos_cc"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(channelId, "GirãoOS Control Center", NotificationManager.IMPORTANCE_MIN)
        )
        val notification = Notification.Builder(this, channelId)
            .setContentTitle("GirãoOS Control Center")
            .setContentText("Swipe down from top-right corner")
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .build()
        startForeground(1, notification)
    }

    private fun addTopRightTrigger() {
        val density = resources.displayMetrics.density
        val params = WindowManager.LayoutParams(
            (110 * density).toInt(),
            (36 * density).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
        }

        var startY = 0f
        triggerZone = View(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> { startY = event.rawY; true }
                    MotionEvent.ACTION_MOVE -> {
                        if (event.rawY - startY > 45 * density && ccOverlay == null) {
                            showControlCenter()
                        }
                        true
                    }
                    else -> false
                }
            }
        }
        wm.addView(triggerZone, params)
    }

    private fun showControlCenter() {
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_control_center, null)
        val panel = view.findViewById<View>(R.id.ccPanel)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        view.findViewById<View>(R.id.ccRoot).setOnClickListener { hideControlCenter() }
        view.findViewById<View>(R.id.btnClose).setOnClickListener { hideControlCenter() }

        view.findViewById<View>(R.id.btnWifi).setOnClickListener {
            hideControlCenter()
            startActivity(Intent(Settings.Panel.ACTION_WIFI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        view.findViewById<View>(R.id.btnBluetooth).setOnClickListener {
            hideControlCenter()
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        view.findViewById<View>(R.id.btnAirplane).setOnClickListener {
            hideControlCenter()
            startActivity(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        view.findViewById<View>(R.id.btnSettings).setOnClickListener {
            hideControlCenter()
            startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        view.findViewById<View>(R.id.btnCamera).setOnClickListener {
            hideControlCenter()
            startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        val btnTorch = view.findViewById<TextView>(R.id.btnTorch)
        btnTorch.setOnClickListener {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            try {
                val id = cm.cameraIdList.firstOrNull() ?: return@setOnClickListener
                isTorchOn = !isTorchOn
                cm.setTorchMode(id, isTorchOn)
                btnTorch.text = if (isTorchOn) "Torch ON" else "Torch"
            } catch (_: Exception) {
                Toast.makeText(this, "Torch unavailable", Toast.LENGTH_SHORT).show()
            }
        }

        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val vol = view.findViewById<SeekBar>(R.id.volumeSlider)
        vol.max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        vol.progress = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        vol.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) am.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        val bri = view.findViewById<SeekBar>(R.id.brightnessSlider)
        bri.progress = try {
            Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        } catch (_: Exception) { 128 }
        bri.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser && Settings.System.canWrite(this@ControlCenterService)) {
                    Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, p.coerceAtLeast(10))
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        ccOverlay = view
        wm.addView(view, params)

        view.alpha = 0f
        panel.translationY = -260f
        view.animate().alpha(1f).setDuration(200).start()
        panel.animate().translationY(0f).setDuration(280).setInterpolator(DecelerateInterpolator(2.0f)).start()
    }

    private fun hideControlCenter() {
        val view = ccOverlay ?: return
        ccOverlay = null
        view.animate().alpha(0f).setDuration(180).withEndAction {
            try { wm.removeView(view) } catch (_: Exception) {}
        }.start()
    }

    override fun onDestroy() {
        super.onDestroy()
        try { wm.removeView(triggerZone) } catch (_: Exception) {}
        hideControlCenter()
    }
}
