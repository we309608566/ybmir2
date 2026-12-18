package com.mir2.scene

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Bitmap

class SceneSelectChar(
    private val onStart: () -> Unit,
    private val frameFor: (String, Int) -> Bitmap? = { _, _ -> null },
    private val characterName: String = "测试勇者",
    private val jobName: String = "战士",
    private val level: Int = 1,
    private val hasCharacter: Boolean = true,
    private val onCreate: (String, String) -> Unit = { _, _ -> },
    private val onCreateCancel: () -> Unit = {},
    private val onDelete: (String) -> Unit = {},
    private val characters: List<com.mir2.net.CharacterPreview> = emptyList(),
    private val onSelect: (String) -> Unit = {}
) : Scene {
    private val start = RectF(390f, 390f, 570f, 450f)
    private val delete = RectF(170f, 420f, 340f, 480f)
    private val create = RectF(620f, 420f, 790f, 480f)
    private val createPanel = RectF(230f, 65f, 730f, 475f)
    private val classBounds = listOf(
        RectF(285f, 185f, 405f, 315f),
        RectF(420f, 185f, 540f, 315f),
        RectF(555f, 185f, 675f, 315f)
    )
    private val maleBounds = RectF(365f, 330f, 470f, 390f)
    private val femaleBounds = RectF(490f, 330f, 595f, 390f)
    private val confirmCreate = RectF(365f, 410f, 490f, 455f)
    private val cancelCreate = RectF(505f, 410f, 595f, 455f)
    private val jobs = listOf("战士", "法师", "道士")
    private val jobFrames = listOf(74, 75, 76)
    private var creationOpen = false
    private var selectedJob = "战士"
    private var female = false
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun update(deltaNanos: Long) = Unit

    override fun draw(canvas: Canvas) {
        canvas.drawColor(Color.rgb(24, 18, 13))
        val background = frameFor("ChrSel", 0)
        if (background != null) {
            val scale = minOf(960f / background.width, 540f / background.height)
            val width = background.width * scale
            val height = background.height * scale
            canvas.drawBitmap(background, null, RectF((960f - width) / 2f, (540f - height) / 2f,
                (960f + width) / 2f, (540f + height) / 2f), paint)
        }
        val jobIndex = jobs.indexOf(jobName).coerceAtLeast(0)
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
            characters.forEach { character ->
                val index = characters.indexOf(character)
                val row = RectF(390f, 185f + index * 52f, 760f, 230f + index * 52f)
                paint.color = if (character.name == characterName) Color.rgb(110, 78, 42) else Color.rgb(54, 42, 30)
                canvas.drawRoundRect(row, 6f, 6f, paint)
                paint.color = Color.rgb(235, 220, 190)
                canvas.drawText("${character.name}  ·  ${character.job}  ·  ${character.gender}  ·  Lv.${character.level}", row.centerX(), row.centerY() + 7f, paint)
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
        if (creationOpen) drawCreationOverlay(canvas)
    }

    private fun drawCreationOverlay(canvas: Canvas) {
        paint.color = Color.argb(175, 0, 0, 0)
        canvas.drawRect(0f, 0f, 960f, 540f, paint)
        val panel = frameFor("Prguse", 73)
        if (panel != null) canvas.drawBitmap(panel, null, createPanel, paint)
        else {
            paint.color = Color.rgb(65, 49, 34)
            canvas.drawRoundRect(createPanel, 12f, 12f, paint)
            paint.color = Color.rgb(190, 160, 110)
            paint.style = Paint.Style.STROKE
            canvas.drawRoundRect(createPanel, 12f, 12f, paint)
            paint.style = Paint.Style.FILL
        }
        paint.color = Color.rgb(236, 215, 174)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 27f
        canvas.drawText("创建角色", 480f, 145f, paint)
        classBounds.forEachIndexed { index, bounds ->
            val frame = frameFor("Prguse", jobFrames[index])
            if (frame != null) canvas.drawBitmap(frame, null, bounds, paint)
            else {
                paint.color = Color.rgb(87, 65, 43)
                canvas.drawRoundRect(bounds, 8f, 8f, paint)
            }
            paint.color = if (selectedJob == jobs[index]) Color.rgb(255, 218, 115) else Color.rgb(220, 205, 174)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = if (selectedJob == jobs[index]) 4f else 1.5f
            canvas.drawRoundRect(bounds, 8f, 8f, paint)
            paint.style = Paint.Style.FILL
            paint.textSize = 19f
            canvas.drawText(jobs[index], bounds.centerX(), bounds.bottom + 24f, paint)
        }
        val male = frameFor("Prguse", 77)
        val femaleFrame = frameFor("Prguse", 78)
        if (male != null) canvas.drawBitmap(male, null, maleBounds, paint)
        if (femaleFrame != null) canvas.drawBitmap(femaleFrame, null, femaleBounds, paint)
        paint.color = if (!female) Color.rgb(255, 218, 115) else Color.rgb(205, 183, 136)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = if (!female) 3f else 1f
        canvas.drawRoundRect(maleBounds, 6f, 6f, paint)
        paint.color = if (female) Color.rgb(255, 218, 115) else Color.rgb(205, 183, 136)
        paint.strokeWidth = if (female) 3f else 1f
        canvas.drawRoundRect(femaleBounds, 6f, 6f, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(236, 215, 174)
        paint.textSize = 16f
        canvas.drawText(if (female) "女" else "男", 480f, 405f, paint)
        val createArt = frameFor("Prguse", 81)
        if (createArt != null) canvas.drawBitmap(createArt, null, confirmCreate, paint)
        else {
            paint.color = Color.rgb(88, 62, 36)
            canvas.drawRoundRect(confirmCreate, 6f, 6f, paint)
            paint.color = Color.WHITE
            canvas.drawText("确定", confirmCreate.centerX(), confirmCreate.centerY() + 6f, paint)
        }
        paint.color = Color.rgb(205, 183, 136)
        canvas.drawRoundRect(cancelCreate, 6f, 6f, paint)
        paint.color = Color.WHITE
        canvas.drawText("取消", cancelCreate.centerX(), cancelCreate.centerY() + 6f, paint)
        paint.textAlign = Paint.Align.LEFT
    }

    fun cancelCreation() {
        creationOpen = false
        onCreateCancel()
    }

    override fun onTap(x: Float, y: Float): Boolean {
        if (creationOpen) {
            classBounds.forEachIndexed { index, bounds ->
                if (bounds.contains(x, y)) {
                    selectedJob = jobs[index]
                    return true
                }
            }
            if (maleBounds.contains(x, y)) { female = false; return true }
            if (femaleBounds.contains(x, y)) { female = true; return true }
            if (confirmCreate.contains(x, y)) {
                onCreate(selectedJob, if (female) "女" else "男")
                return true
            }
            if (cancelCreate.contains(x, y) || !createPanel.contains(x, y)) {
                cancelCreation()
                return true
            }
            return true
        }
        if (create.contains(x, y)) { creationOpen = true; return true }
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
