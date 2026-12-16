package com.linkdrop.app.overlay

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.linkdrop.app.LinkDropApplication
import com.linkdrop.app.R
import com.linkdrop.app.ui.ClipboardQuickActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

class FloatingBubbleService : Service() {

    private var windowManager: WindowManager? = null
    private var rootView: View? = null

    override fun onCreate() {
        super.onCreate()
        _isRunning.value = true
        startAsForeground()
        attachBubbleView()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        _isRunning.value = false
        rootView?.let { runCatching { windowManager?.removeView(it) } }
        rootView = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startAsForeground() {
        val stopIntent = PendingIntent.getService(
            this,
            3001,
            Intent(this, FloatingBubbleService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(this, LinkDropApplication.CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_tile_linkdrop)
            .setContentTitle("Bolinha rápida do LinkDrop")
            .setContentText("Toque na bolinha para baixar ou enfileirar o link copiado")
            .setOngoing(true)
            .addAction(0, "Fechar", stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun attachBubbleView() {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        val wm = getSystemService(WindowManager::class.java) ?: return
        windowManager = wm
        val density = resources.displayMetrics.density
        val bubblePx = (52 * density).toInt()
        val closePx = (20 * density).toInt()

        val container = FrameLayout(this)

        val circleBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#141619"))
            setStroke((2 * density).toInt(), Color.parseColor("#10B981"))
        }

        val iconView = ImageView(this).apply {
            setImageResource(R.drawable.ic_tile_linkdrop)
            setColorFilter(Color.parseColor("#34D399"))
            val pad = (13 * density).toInt()
            setPadding(pad, pad, pad, pad)
            background = circleBg
            elevation = 8 * density
        }
        container.addView(iconView, FrameLayout.LayoutParams(bubblePx, bubblePx))

        val closeBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#1E252C"))
            setStroke((1 * density).toInt(), Color.parseColor("#475569"))
        }
        val closeView = TextView(this).apply {
            text = "×"
            textSize = 11f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = closeBg
            setOnClickListener { stopSelf() }
        }
        val closeParams = FrameLayout.LayoutParams(closePx, closePx).apply {
            gravity = Gravity.TOP or Gravity.END
        }
        container.addView(closeView, closeParams)

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * density).toInt()
            y = (260 * density).toInt()
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        iconView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = initialX + dx
                    params.y = initialY + dy
                    runCatching { wm.updateViewLayout(container, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val intent = Intent(this, ClipboardQuickActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                        }
                        startActivity(intent)
                    }
                    true
                }
                else -> false
            }
        }

        wm.addView(container, params)
        rootView = container
    }

    companion object {
        private const val NOTIFICATION_ID = 4102
        private const val ACTION_STOP = "com.linkdrop.app.overlay.STOP"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning

        fun start(context: Context) {
            val intent = Intent(context, FloatingBubbleService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingBubbleService::class.java))
        }
    }
}