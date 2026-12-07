package com.jcc.bot

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import kotlin.math.abs

class FloatingControlService : Service() {

    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA_INTENT = "data_intent"
        private const val CHANNEL_ID = "jcc_bot_channel"
        private const val NOTIF_ID = 1001
    }

    private lateinit var windowManager: WindowManager
    private lateinit var panelView: LinearLayout
    private lateinit var panelParams: WindowManager.LayoutParams
    private var debugOverlayView: DebugOverlayView? = null

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val botEngine = BotEngine()
    private var captureManager: ScreenCaptureManager? = null
    private var botJob: Job? = null

    private var selectedLineup: LineupPreset = S19Config.lineups.first()
    private var isRunning = false
    private var isCollapsed = false

    private var autoLootOrbs = true
    private var autoPickAugment = true
    private var autoBuyShop = true
    private var autoRollShop = false
    private var showDebugOverlay = false
    private var editRoiMode = false

    private lateinit var titleText: TextView
    private lateinit var logText: TextView
    private lateinit var toggleBtn: Button
    private lateinit var cbDebugBox: CheckBox
    private lateinit var cbEditBox: CheckBox

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        TabletRoi.load(this)
        buildFloatingPanel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundCompat()

        if (captureManager == null && intent != null) {
            val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(EXTRA_DATA_INTENT, Intent::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(EXTRA_DATA_INTENT)
            }
            if (resultCode == Activity.RESULT_OK && data != null) {
                initProjection(resultCode, data)
            } else {
                logText.text = "状态: 缺少录屏权限，请从主页启动"
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "JCC 托管录屏服务", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val notif: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("JCC Tablet Bot 运行中")
            .setContentText("正在为 S19 棱彩音乐盛典提供视觉识别支持")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun initProjection(resultCode: Int, data: Intent) {
        val pm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = pm.getMediaProjection(resultCode, data)
        val size = TabletRoi.getRealScreenSize(windowManager)
        val realW = maxOf(size.x, size.y)
        val realH = minOf(size.x, size.y)
        val dpi = resources.displayMetrics.densityDpi

        captureManager = ScreenCaptureManager(projection, realW, realH, dpi) {
            serviceScope.launch {
                stopBotLoop()
                logText.text = "状态: 系统已回收录屏权限，请重新启动"
            }
        }.apply { start() }

        logText.text = "就绪(${realW}x${realH}) · 等待开始"
    }

    private fun buildFloatingPanel() {
        panelView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 14, 18, 14)
            setBackgroundColor(0xD91A1B26.toInt())
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        titleText = TextView(this).apply {
            text = "≡ ${selectedLineup.name}"
            textSize = 13f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(4, 8, 16, 8)
        }

        val collapseBtn = Button(this).apply {
            text = "收起"
            textSize = 11f
        }

        headerRow.addView(titleText)
        headerRow.addView(collapseBtn)

        val bodyContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val cbOrb = makeCheckBox("捡球", autoLootOrbs) { autoLootOrbs = it }
        val cbAug = makeCheckBox("海克斯", autoPickAugment) { autoPickAugment = it }
        val cbBuy = makeCheckBox("拿牌", autoBuyShop) { autoBuyShop = it }
        row1.addView(cbOrb)
        row1.addView(cbAug)
        row1.addView(cbBuy)

        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val cbRoll = makeCheckBox("${selectedLineup.minInterestGold}金D牌", autoRollShop) { autoRollShop = it }
        cbDebugBox = makeCheckBox("调试框", showDebugOverlay) { checked ->
            showDebugOverlay = checked
            if (!checked && editRoiMode) {
                editRoiMode = false
                if (::cbEditBox.isInitialized) cbEditBox.isChecked = false
            }
            refreshDebugOverlay()
        }
        cbEditBox = makeCheckBox("调框", editRoiMode) { checked ->
            editRoiMode = checked
            if (checked && !showDebugOverlay) {
                showDebugOverlay = true
                cbDebugBox.isChecked = true
            }
            refreshDebugOverlay()
            if (!checked) {
                TabletRoi.save(this)
                Toast.makeText(this, "已保存框位", Toast.LENGTH_SHORT).show()
            }
        }
        val resetRoiBtn = Button(this).apply {
            text = "重置"
            textSize = 11f
            setOnClickListener {
                TabletRoi.reset(this@FloatingControlService)
                debugOverlayView?.invalidate()
                Toast.makeText(this@FloatingControlService, "已恢复默认框位", Toast.LENGTH_SHORT).show()
            }
        }
        row2.addView(cbRoll)
        row2.addView(cbDebugBox)
        row2.addView(cbEditBox)
        row2.addView(resetRoiBtn)

        val switchBtn = Button(this).apply {
            text = "切换S19阵容"
            textSize = 12f
            setOnClickListener {
                val idx = (S19Config.lineups.indexOf(selectedLineup) + 1) % S19Config.lineups.size
                selectedLineup = S19Config.lineups[idx]
                titleText.text = "≡ ${selectedLineup.name}"
                cbRoll.text = "${selectedLineup.minInterestGold}金D牌"
            }
        }

        toggleBtn = Button(this).apply {
            text = "开始托管"
            textSize = 12f
            setOnClickListener {
                if (!isRunning) startBotLoop() else stopBotLoop()
            }
        }

        logText = TextView(this).apply {
            text = "阶段:-- | 等待录屏..."
            textSize = 11f
            setTextColor(0xFFA9B1D6.toInt())
            setPadding(4, 6, 4, 2)
            setOnClickListener {
                if (AutoActionService.instance == null) {
                    val i = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(i)
                }
            }
        }

        collapseBtn.setOnClickListener {
            isCollapsed = !isCollapsed
            collapseBtn.text = if (isCollapsed) "展开" else "收起"
            bodyContainer.visibility = if (isCollapsed) View.GONE else View.VISIBLE
        }

        bodyContainer.addView(switchBtn)
        bodyContainer.addView(row1)
        bodyContainer.addView(row2)
        bodyContainer.addView(toggleBtn)
        bodyContainer.addView(logText)

        panelView.addView(headerRow)
        panelView.addView(bodyContainer)

        panelParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 110
        }

        attachDragListener(titleText)
        windowManager.addView(panelView, panelParams)
    }

    private fun makeCheckBox(label: String, initial: Boolean, onChange: (Boolean) -> Unit): CheckBox {
        return CheckBox(this).apply {
            text = label
            textSize = 11f
            isChecked = initial
            setTextColor(0xFFE0E0E0.toInt())
            setOnCheckedChangeListener { _, isChecked -> onChange(isChecked) }
        }
    }

    private fun attachDragListener(dragHandle: View) {
        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        dragHandle.setOnTouchListener { _, event ->
            val screen = TabletRoi.getRealScreenSize(windowManager)
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = panelParams.x
                    initY = panelParams.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val maxX = (screen.x - panelView.width).coerceAtLeast(0)
                    val maxY = (screen.y - panelView.height).coerceAtLeast(0)
                    panelParams.x = (initX + (event.rawX - touchX).toInt()).coerceIn(0, maxX)
                    panelParams.y = (initY + (event.rawY - touchY).toInt()).coerceIn(0, maxY)
                    windowManager.updateViewLayout(panelView, panelParams)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    abs(event.rawX - touchX) > 10 || abs(event.rawY - touchY) > 10
                }
                else -> false
            }
        }
    }

    private fun refreshDebugOverlay() {
        if (showDebugOverlay) {
            if (debugOverlayView == null) {
                val view = DebugOverlayView(this).apply {
                    editMode = editRoiMode
                    onRoiChanged = { TabletRoi.save(this@FloatingControlService) }
                }
                val flags = buildOverlayFlags(editRoiMode)
                val lp = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    flags,
                    PixelFormat.TRANSLUCENT
                )
                windowManager.addView(view, lp)
                debugOverlayView = view
            } else {
                val view = debugOverlayView!!
                view.editMode = editRoiMode
                val lp = view.layoutParams as WindowManager.LayoutParams
                lp.flags = buildOverlayFlags(editRoiMode)
                windowManager.updateViewLayout(view, lp)
            }
            // 确保主控悬浮窗始终在调试层上方，方便取消调框或点按钮
            if (::panelView.isInitialized && panelView.isAttachedToWindow) {
                windowManager.removeView(panelView)
                windowManager.addView(panelView, panelParams)
            }
        } else if (debugOverlayView != null) {
            windowManager.removeView(debugOverlayView)
            debugOverlayView = null
        }
    }

    private fun buildOverlayFlags(editable: Boolean): Int {
        val base = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        return if (editable) base else base or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
    }

    private fun startBotLoop() {
        val cap = captureManager
        if (cap == null) {
            Toast.makeText(this, "请先从主页授权录屏权限", Toast.LENGTH_SHORT).show()
            return
        }
        if (AutoActionService.instance == null) {
            logText.text = "错误: 未开启无障碍服务(点此去开启)"
            Toast.makeText(this, "请先开启 JCC Tablet Bot 无障碍服务", Toast.LENGTH_SHORT).show()
            return
        }

        isRunning = true
        toggleBtn.text = "暂停托管"
        botEngine.reset()

        botJob?.cancel()
        botJob = serviceScope.launch(Dispatchers.Default) {
            while (isActive && isRunning) {
                val screen = TabletRoi.getRealScreenSize(windowManager)
                val opts = BotOptions(
                    lineup = selectedLineup,
                    autoLootOrbs = autoLootOrbs,
                    autoPickAugment = autoPickAugment,
                    autoBuyShop = autoBuyShop,
                    autoRollShop = autoRollShop
                )
                val report = botEngine.tick(cap, screen.x, screen.y, opts)
                withContext(Dispatchers.Main) {
                    val stageTxt = report.stage ?: "--"
                    val goldTxt = report.gold?.toString() ?: "--"
                    logText.text = "阶段:$stageTxt 金:$goldTxt\n${report.actionSummary}"
                    debugOverlayView?.updateOrbs(report.orbs)
                }
                delay(report.nextDelayMs)
            }
        }
    }

    private fun stopBotLoop() {
        isRunning = false
        botJob?.cancel()
        botJob = null
        if (::toggleBtn.isInitialized) {
            toggleBtn.text = "开始托管"
        }
    }

    override fun onDestroy() {
        stopBotLoop()
        showDebugOverlay = false
        editRoiMode = false
        refreshDebugOverlay()
        captureManager?.stop()
        captureManager = null
        serviceScope.cancel()
        if (::panelView.isInitialized) {
            windowManager.removeView(panelView)
        }
        super.onDestroy()
    }
}
