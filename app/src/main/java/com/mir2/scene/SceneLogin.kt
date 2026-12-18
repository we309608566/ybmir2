package com.mir2.scene

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Bitmap

class SceneLogin(private val onLogin: () -> Unit, private val onSettings: () -> Unit = {}, private val onCredentials: () -> Unit = {}, private val onRegister: () -> Unit = {}, private val onChangePassword: () -> Unit = {}, private val frameFor: (String, Int) -> Bitmap? = { _, _ -> null }) : Scene {
    private val button = RectF(405f, 350f, 555f, 405f)
    private val settings = RectF(680f, 450f, 920f, 510f)
    private val accountField = RectF(400f, 215f, 625f, 260f)
    private val passwordField = RectF(400f, 270f, 625f, 315f)
    private val registerButton = RectF(300f, 420f, 450f, 465f)
    private val changePasswordButton = RectF(470f, 420f, 650f, 465f)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    @Volatile private var statusText: String = ""
    @Volatile private var accountValue: String = "123456"
    @Volatile private var passwordValue: String = "123456"

    fun showStatus(value: String) { statusText = value }
    fun credentials(): Pair<String, String> = accountValue to passwordValue
    fun setCredentials(account: String, password: String) {
        accountValue = account
        passwordValue = password
    }

    override fun update(deltaNanos: Long) = Unit

    override fun draw(canvas: Canvas) {
        canvas.drawColor(Color.rgb(18, 14, 10))
        val background = frameFor("ChrSel", 22) ?: frameFor("ChrSel", 0)
        if (background != null) {
            val scale = minOf(960f / background.width, 540f / background.height)
            val width = background.width * scale
            val height = background.height * scale
            canvas.drawBitmap(background, null, RectF((960f - width) / 2f, (540f - height) / 2f,
                (960f + width) / 2f, (540f + height) / 2f), paint)
        }
        paint.color = Color.rgb(196, 172, 122)
        paint.textSize = 34f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("MIR2", 480f, 145f, paint)
        paint.textSize = 19f
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("账号", 335f, 245f, paint)
        canvas.drawText("密码", 335f, 300f, paint)
        paint.color = Color.rgb(45, 37, 27)
        canvas.drawRoundRect(accountField, 5f, 5f, paint)
        canvas.drawRoundRect(passwordField, 5f, 5f, paint)
        paint.color = Color.rgb(205, 183, 136)
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = 18f
        canvas.drawText(accountValue, accountField.left + 12f, accountField.centerY() + 6f, paint)
        canvas.drawText("•".repeat(passwordValue.length.coerceAtMost(16)), passwordField.left + 12f, passwordField.centerY() + 6f, paint)
        val loginButton = frameFor("Prguse", 60)
        if (loginButton != null) canvas.drawBitmap(loginButton, null, button, paint)
        else {
            paint.color = Color.rgb(88, 62, 36)
            canvas.drawRoundRect(button, 8f, 8f, paint)
            paint.color = Color.WHITE
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText("登录", button.centerX(), button.centerY() + 7f, paint)
        }
        val registerArt = frameFor("Prguse", 61)
        if (registerArt != null) canvas.drawBitmap(registerArt, null, registerButton, paint)
        else {
            paint.color = Color.rgb(88, 62, 36)
            canvas.drawRoundRect(registerButton, 6f, 6f, paint)
            paint.color = Color.WHITE
            canvas.drawText("注册", registerButton.centerX(), registerButton.centerY() + 6f, paint)
        }
        val passwordArt = frameFor("Prguse", 50)
        if (passwordArt != null) canvas.drawBitmap(passwordArt, null, changePasswordButton, paint)
        else {
            paint.color = Color.rgb(88, 62, 36)
            canvas.drawRoundRect(changePasswordButton, 6f, 6f, paint)
            paint.color = Color.WHITE
            canvas.drawText("修改密码", changePasswordButton.centerX(), changePasswordButton.centerY() + 6f, paint)
        }
        paint.textAlign = Paint.Align.LEFT
        paint.color = Color.rgb(170, 150, 112)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 15f
        canvas.drawText("服务器设置", settings.centerX(), settings.centerY() + 5f, paint)
        if (statusText.isNotEmpty()) {
            paint.color = Color.rgb(220, 105, 85)
            paint.textSize = 17f
            canvas.drawText(statusText, 480f, 337f, paint)
        }
        paint.textAlign = Paint.Align.LEFT
    }

    override fun onTap(x: Float, y: Float): Boolean {
        if (settings.contains(x, y)) { onSettings(); return true }
        if (accountField.contains(x, y) || passwordField.contains(x, y)) {
            onCredentials()
            return true
        }
        if (registerButton.contains(x, y)) { onRegister(); return true }
        if (changePasswordButton.contains(x, y)) { onChangePassword(); return true }
        if (!button.contains(x, y)) return false
        onLogin()
        return true
    }
}
