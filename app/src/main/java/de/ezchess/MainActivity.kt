package de.ezchess

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private val reqCapture = 7
    private lateinit var startBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (24 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 3, pad, pad)
            setBackgroundColor(Color.rgb(24, 26, 27))
        }
        root.addView(TextView(this).apply {
            text = "ezchess"; textSize = 34f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = "Stockfish overlay. Start it, then open any chess app: ezchess finds the board on screen " +
                "and draws arrows.\n\n" +
                "  ● green = your best move\n" +
                "  ● red = the move expected from your opponent\n\n" +
                "Tips:\n" +
                "• Open a new game (starting position) once per app/piece style so ezchess learns the pieces.\n" +
                "• If it got whose turn it is wrong, tap the score pill to flip.\n" +
                "• Tap the knight to pause, drag to move it, long-press to stop.\n" +
                "• Only use it for analysis or against bots — engine help in games against people is cheating."
            textSize = 15f; setTextColor(Color.rgb(200, 200, 200)); setPadding(0, pad, 0, pad)
        })
        startBtn = Button(this).apply {
            textSize = 18f
            setOnClickListener { start() }
        }
        root.addView(startBtn)
        root.addView(Button(this).apply {
            text = "Stop overlay"
            setOnClickListener { startService(Intent(this@MainActivity, OverlayService::class.java).setAction(OverlayService.ACTION_STOP)) }
        })
        root.gravity = Gravity.TOP
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        startBtn.text = if (!Settings.canDrawOverlays(this)) "1. Allow drawing over other apps" else "Start overlay"
    }

    private fun start() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        val mpm = getSystemService(MediaProjectionManager::class.java)
        val intent = if (Build.VERSION.SDK_INT >= 34)
            mpm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        else mpm.createScreenCaptureIntent()
        @Suppress("DEPRECATION")
        startActivityForResult(intent, reqCapture)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != reqCapture || resultCode != RESULT_OK || data == null) return
        startForegroundService(Intent(this, OverlayService::class.java)
            .putExtra(OverlayService.EXTRA_CODE, resultCode)
            .putExtra(OverlayService.EXTRA_DATA, data))
        moveTaskToBack(true)
    }
}
