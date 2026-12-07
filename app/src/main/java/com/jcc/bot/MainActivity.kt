package com.jcc.bot

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    companion object {
        private const val REQ_MEDIA_PROJECTION = 1001
        private const val REQ_POST_NOTIF = 1002
    }

    private lateinit var accStatusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 56, 48, 48)
        }

        val title = TextView(this).apply {
            text = "JCC Tablet Bot (S19 棱彩音乐盛典)"
            textSize = 20f
        }

        accStatusText = TextView(this).apply {
            textSize = 14f
            setPadding(0, 12, 0, 20)
        }

        val overlayBtn = Button(this).apply {
            text = "1. 授予悬浮窗权限"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                } else {
                    Toast.makeText(this@MainActivity, "悬浮窗权限已开启", Toast.LENGTH_SHORT).show()
                }
            }
        }

        val accBtn = Button(this).apply {
            text = "2. 开启无障碍手势服务"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        val startBtn = Button(this).apply {
            text = "3. 授权录屏并启动悬浮窗"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "请先开启悬浮窗权限", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_POST_NOTIF)
                    return@setOnClickListener
                }
                requestScreenCapture()
            }
        }

        layout.addView(title)
        layout.addView(accStatusText)
        layout.addView(overlayBtn)
        layout.addView(accBtn)
        layout.addView(startBtn)
        setContentView(layout)
    }

    override fun onResume() {
        super.onResume()
        val accOk = AutoActionService.instance != null
        val overlayOk = Settings.canDrawOverlays(this)
        accStatusText.text = "悬浮窗: ${if (overlayOk) "已授权" else "未授权"}  |  无障碍: ${if (accOk) "已连接" else "未开启"}"
    }

    private fun requestScreenCapture() {
        val pm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(pm.createScreenCaptureIntent(), REQ_MEDIA_PROJECTION)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_POST_NOTIF) {
            requestScreenCapture()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_MEDIA_PROJECTION) {
            if (resultCode == RESULT_OK && data != null) {
                val svcIntent = Intent(this, FloatingControlService::class.java).apply {
                    putExtra(FloatingControlService.EXTRA_RESULT_CODE, resultCode)
                    putExtra(FloatingControlService.EXTRA_DATA_INTENT, data)
                }
                startForegroundService(svcIntent)
                Toast.makeText(this, "已启动悬浮窗与识别服务，可切到金铲铲", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "未授予录屏权限，无法启用视觉识别", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
