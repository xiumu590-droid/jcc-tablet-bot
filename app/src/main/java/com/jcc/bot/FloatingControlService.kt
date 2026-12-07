package com.jcc.bot

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class FloatingControlService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var panelView: LinearLayout
    private var selectedLineup: LineupPreset = S19Config.lineups.first()
    private var isRunning = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        panelView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 20, 24, 20)
            setBackgroundColor(0xCC1E1E2E.toInt())
        }

        val statusText = TextView(this).apply {
            text = "阵容: ${selectedLineup.name}"
            setTextColor(0xFFFFFFFF.toInt())
        }

        val switchBtn = Button(this).apply {
            text = "切换S19阵容"
            setOnClickListener {
                val idx = (S19Config.lineups.indexOf(selectedLineup) + 1) % S19Config.lineups.size
                selectedLineup = S19Config.lineups[idx]
                statusText.text = "阵容: ${selectedLineup.name}"
            }
        }

        val toggleBtn = Button(this).apply {
            text = "开始托管"
            setOnClickListener {
                isRunning = !isRunning
                text = if (isRunning) "暂停托管" else "开始托管"
            }
        }

        panelView.addView(statusText)
        panelView.addView(switchBtn)
        panelView.addView(toggleBtn)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 120
        }

        windowManager.addView(panelView, params)
    }

    override fun onDestroy() {
        if (::panelView.isInitialized) windowManager.removeView(panelView)
        super.onDestroy()
    }
}
