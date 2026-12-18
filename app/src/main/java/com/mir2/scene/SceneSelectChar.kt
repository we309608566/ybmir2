package com.mir2.scene

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Bitmap

class SceneSelectChar(private val onStart: () -> Unit, private val frameFor: (String, Int) -> Bitmap? = { _, _ -> null }, private val characterName: String = "测试勇者", private val jobName: String = "战士", private val level: Int = 1, private val hasCharacter: Boolean = true, private val onCreate: () -> Unit = {}, private val onDelete: (String) -> Unit = {}, private val characters: List<com.mir2.net.CharacterPreview> = emptyList(), private val onSelect: (String) -> Unit = {}) : Scene {
    private val start = RectF(390f, 390f, 570f, 450f)
    private val delete = RectF(170f, 420f, 340f, 480f)
    private val create = RectF(620f, 420f, 790f, 480f)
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
        val character = if (hasCharacter) frameFor("ChrSel", 60 + jobIndex * 40) else null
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
        if (characters.isNotEmpty()) {
            characters.forEachIndexed { index, character ->
                val row = RectF(390f, 185f + index * 52f, 760f, 230f + index * 52f)
                paint.color = if (character.name == characterName) Color.rgb(110, 78, 42) else Color.rgb(54, 42, 30)
                canvas.drawRoundRect(row, 6f, 6f, paint)
                paint.color = Color.rgb(235, 220, 190)
                canvas.drawText("${character.name}  ·  ${character.job}  ·  Lv.${character.level}", row.centerX(), row.centerY() + 7f, paint)
            }
        } else {
            paint.color = Color.rgb(235, 190, 115)
            canvas.drawText("尚无角色，请先创建角色", 480f, 330f, paint)
        }
        if (hasCharacter) {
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
        if (hasCharacter) {
            val deleteButton = frameFor("Prguse", 70)
            if (deleteButton != null) canvas.drawBitmap(deleteButton, null, delete, paint)
            else {
                paint.color = Color.rgb(88, 62, 36)
                canvas.drawRoundRect(delete, 8f, 8f, paint)
                paint.color = Color.WHITE
                paint.textSize = 18f
                canvas.drawText("删除角色", delete.centerX(), delete.centerY() + 6f, paint)
            }
        }
        val createButton = frameFor("Prguse", 69)
        if (createButton != null) canvas.drawBitmap(createButton, null, create, paint)
        else {
            paint.color = Color.rgb(88, 62, 36)
            canvas.drawRoundRect(create, 8f, 8f, paint)
            paint.color = Color.WHITE
            paint.textSize = 18f
            canvas.drawText("创建角色", create.centerX(), create.centerY() + 6f, paint)
        }
    }
    override fun onTap(x: Float, y: Float): Boolean {
        if (create.contains(x, y)) { onCreate(); return true }
        characters.forEachIndexed { index, character ->
            val row = RectF(390f, 185f + index * 52f, 760f, 230f + index * 52f)
            if (row.contains(x, y)) {
                if (character.name != characterName) onSelect(character.name)
                return true
            }
        }
        if (hasCharacter && delete.contains(x, y)) { onDelete(characterName); return true }
        if (!hasCharacter || !start.contains(x, y)) return false
        onStart()
        return true
    }
}
