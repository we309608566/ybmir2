package com.ybmir2
import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

/** Minimal launch surface for Phase A0. Game systems are added in later tasks. */
class GameActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        val label = TextView(this).apply {
            text = "ybmir2\nA0 engine scaffold"
            textSize = 22f
            gravity = Gravity.CENTER
        }
        setContentView(label)
    }
}
