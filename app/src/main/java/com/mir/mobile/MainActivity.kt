package com.mir.mobile

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager
import com.mir.mobile.core.MirGameLoop

class MainActivity : Activity() {
    private lateinit var loop: MirGameLoop
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN)
        loop = MirGameLoop(this)
        setContentView(loop.view)
    }
    override fun onResume() {
        super.onResume()
        if (::loop.isInitialized) { loop.view.onResume(); loop.start() }
    }
    override fun onPause() {
        if (::loop.isInitialized) { loop.stop(); loop.view.onPause() }
        super.onPause()
    }
    override fun onDestroy() {
        if (::loop.isInitialized) loop.release()
        super.onDestroy()
    }
}