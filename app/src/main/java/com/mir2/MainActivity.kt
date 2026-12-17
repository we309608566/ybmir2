package com.mir2

import android.app.Activity
import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.content.pm.ActivityInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

class MainActivity : Activity(), SurfaceHolder.Callback {
    private lateinit var surface: SurfaceView
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        )
        surface = SurfaceView(this)
        surface.holder.addCallback(this)
        setContentView(surface)
    }

    override fun surfaceCreated(holder: SurfaceHolder) = renderInitialFrame(holder)
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = renderInitialFrame(holder)
    override fun surfaceDestroyed(holder: SurfaceHolder) = Unit

    private fun renderInitialFrame(holder: SurfaceHolder) {
        val canvas: Canvas = holder.lockCanvas() ?: return
        try {
            canvas.drawColor(Color.BLACK)
            val sx = canvas.width / 960f
            val sy = canvas.height / 540f
            val scale = minOf(sx, sy)
            canvas.save()
            canvas.translate((canvas.width - 960f * scale) / 2f, (canvas.height - 540f * scale) / 2f)
            canvas.scale(scale, scale)
            paint.color = Color.rgb(210, 190, 145)
            paint.textSize = 28f
            canvas.drawText("MIR2 · Kotlin Engine Bootstrap", 280f, 250f, paint)
            paint.textSize = 16f
            canvas.drawText("P0 SurfaceView / Canvas baseline", 350f, 285f, paint)
            canvas.restore()
        } finally {
            holder.unlockCanvasAndPost(canvas)
        }
    }
}
