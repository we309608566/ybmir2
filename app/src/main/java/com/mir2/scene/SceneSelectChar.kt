package com.mir2.scene

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Bitmap

class SceneSelectChar(private val onStart: () -> Unit, private val frameFor: (String, Int) -> Bitmap? = { _, _ -> null }, private val characterName: String = "测试勇者", private val jobName: String = "战士", private val level: Int = 1) : Scene {
    private val start = RectF(390f, 390f, 570f, 450f)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun update(deltaNanos: Long) = Unit
    override fun draw(canvas: Canvas) {
        canvas.drawColor(Color.rgb(24, 18, 13))
        val background = frameFor("Prguse", 65)
        if (background != null) {
            val scale = minOf(960f / background.width, 540f / background.height)
            val width = background.width * scale
            val height = background.height * scale
            canvas.drawBitmap(background, null, RectF((960f - width) / 2f, (540f - height) / 2f,
                (960f + width) / 2f, (540f + height) / 2f), paint)
        }
        val jobIndex = when (jobName) {
            "法师", "魔法师" -> 1
            "道士" -> 2
            else -> 0
        }
        val character = frameFor("ChrSel", 60 + jobIndex * 40)
        if (character != null) {
            val scale = minOf(160f / character.width, 220f / character.height)
            val width = character.width * scale
            val height = character.height * scale
            canvas.drawBitmap(character, null, RectF(225f - width / 2f, 300f - height / 2f,
                225f + width / 2f, 300f + height / 2f), paint)
        }
        paint.color = Color.rgb(205, 183, 136)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 28f
        canvas.drawText("选择角色", 480f, 140f, paint)
        paint.textSize = 21f
        canvas.drawText("$characterName  ·  $jobName  ·  Lv.$level", 480f, 260f, paint)
        val startButton = frameFor("Prguse", 68)
        if (startButton != null) canvas.drawBitmap(startButton, null, start, paint)
        else {
            paint.color = Color.rgb(88, 62, 36)
            canvas.drawRoundRect(start, 8f, 8f, paint)
            paint.color = Color.WHITE
            paint.textSize = 20f
            canvas.drawText("开始游戏", start.centerX(), start.centerY() + 7f, paint)
        }
    }
    override fun onTap(x: Float, y: Float): Boolean {
        if (!start.contains(x, y)) return false
        onStart()
        return true
    }
}
