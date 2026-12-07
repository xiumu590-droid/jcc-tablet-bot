package com.jcc.bot

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.*
import kotlin.math.abs

class FloatingControlService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var panelView: LinearLayout
    private lateinit var params: WindowManager.LayoutParams
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var selectedLineup: LineupPreset = S19Config.lineups.first()
    private var isRunning = false
    private var isCollapsed = false
    private var botJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        panelView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 16, 20, 16)
            setBackgroundColor(0xCC1E1E2E.toInt())
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val statusText = TextView(this).apply {
            text = "≡ ${selectedLineup.name}"
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 8, 16, 8)
        }

        val collapseBtn = Button(this).apply {
            text = "收起"
            textSize = 11f
        }

        val switchBtn = Button(this).apply {
            text = "切换S19阵容"
            setOnClickListener {
                val idx = (S19Config.lineups.indexOf(selectedLineup) + 1) % S19Config.lineups.size
                selectedLineup = S19Config.lineups[idx]
                statusText.text = "≡ ${selectedLineup.name}"
            }
        }

        val toggleBtn = Button(this).apply {
            text = "开始托管"
            setOnClickListener {
                isRunning = !isRunning
                text = if (isRunning) "暂停托管" else "开始托管"
                if (isRunning) startBotLoop() else botJob?.cancel()
            }
        }

        collapseBtn.setOnClickListener {
            isCollapsed = !isCollapsed
            collapseBtn.text = if (isCollapsed) "展开" else "收起"
            val vis = if (isCollapsed) View.GONE else View.VISIBLE
            switchBtn.visibility = vis
            toggleBtn.visibility = vis
        }

        headerRow.addView(statusText)
        headerRow.addView(collapseBtn)
        panelView.addView(headerRow)
        panelView.addView(switchBtn)
        panelView.addView(toggleBtn)

        params = WindowManager.LayoutParams(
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

        // 支持按住标题栏自由拖动悬浮窗
        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        statusText.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initX + (event.rawX - touchX).toInt()
                    params.y = initY + (event.rawY - touchY).toInt()
                    windowManager.updateViewLayout(panelView, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    abs(event.rawX - touchX) > 10 || abs(event.rawY - touchY) > 10
                }
                else -> false
            }
        }

        windowManager.addView(panelView, params)
    }

    private fun startBotLoop() {
        botJob?.cancel()
        botJob = serviceScope.launch(Dispatchers.Default) {
            val dm = resources.displayMetrics
            val w = dm.widthPixels
            val h = dm.heightPixels
            // 棋盘中央常见奖励球落点比例
            val orbPoints = listOf(
                0.42f to 0.45f,
                0.58f to 0.45f,
                0.50f to 0.36f,
                0.38f to 0.54f,
                0.62f to 0.54f
            )
            var idx = 0
            while (isActive && isRunning) {
                val (rx, ry) = orbPoints[idx % orbPoints.size]
                AutoActionService.instance?.tapRatio(rx, ry, w, h)
                idx++
                delay(1200)
            }
        }
    }

    override fun onDestroy() {
        botJob?.cancel()
        serviceScope.cancel()
        if (::panelView.isInitialized) windowManager.removeView(panelView)
        super.onDestroy()
    }
}
