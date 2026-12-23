package com.ybmir2.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.util.Log
import android.view.MotionEvent
import android.view.SurfaceView
import java.nio.charset.Charset

class GameView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : SurfaceView(ctx, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private external fun nativeTap(x: Float, y: Float)
    private external fun nativeLogin(accountGbk: ByteArray, passwordGbk: ByteArray): Boolean
    private external fun nativePoll(): String

    init { System.loadLibrary("mir2_core"); setWillNotDraw(false) }

    fun login(account: String, password: String) {
        try {
            val gbk = Charset.forName("GBK")
            val a = account.toByteArray(gbk)
            val p = password.toByteArray(gbk)
            if (a.size > 16 || p.size > 16) {
                Log.e("YBMir2", "账号或密码 GBK 编码超过 16 字节")
                return
            }
            Thread {
                try {
                    if (!nativeLogin(a, p)) Log.e("YBMir2", "nativeLogin 启动失败")
                } catch (e: Exception) {
                    Log.e("YBMir2", "nativeLogin 异常", e)
                }
            }.start()
        } catch (e: Exception) {
            Log.e("YBMir2", "GBK 编码失败", e)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.rgb(25, 20, 16))
        paint.color = Color.WHITE
        paint.textSize = 20f
        canvas.drawText("YBMir2 Phase 1 · 原生登录基线", 24f, 36f, paint)
        paint.textSize = 13f
        canvas.drawText("WIL/WIX 解码尚未通过原版格式核验，当前禁止渲染猜测帧", 24f, 60f, paint)
        val error = nativePoll()
        if (error.isNotEmpty()) canvas.drawText(error, 24f, 84f, paint)
        postInvalidateDelayed(250)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) nativeTap(event.x, event.y)
        return true
    }
}
