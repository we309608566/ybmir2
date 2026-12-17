package com.mir2

import android.app.Activity
import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import com.mir2.engine.Canvas2D
import com.mir2.engine.Loop

class MainActivity : Activity(), SurfaceHolder.Callback {
    private lateinit var surface: SurfaceView
    private val canvas2D = Canvas2D()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var loop: Loop? = null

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

    override fun surfaceCreated(holder: SurfaceHolder) {
        loop = Loop(holder, update = { /* P0 logic tick; gameplay systems attach in later milestones */ }) { canvas ->
            canvas2D.begin(canvas) { logical, p ->
                logical.drawColor(Color.BLACK)
                p.color = Color.rgb(210, 190, 145)
                p.textSize = 28f
                logical.drawText("MIR2 · Kotlin Engine", 330f, 250f, p)
                p.textSize = 16f
                logical.drawText("P0 · 960×540 · SurfaceView / Canvas", 320f, 285f, p)
            }
        }.also { it.start() }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        loop?.stop()
        loop = null
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        return event.action == MotionEvent.ACTION_DOWN || super.onTouchEvent(event)
    }

    override fun onPause() {
        loop?.stop()
        loop = null
        super.onPause()
    }
}
