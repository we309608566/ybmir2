package com.ybmir2.game

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val game = GameView(this)
        val account = EditText(this).apply { hint = "账号"; setSingleLine(true) }
        val password = EditText(this).apply { hint = "密码"; setSingleLine(true); inputType = 0x81 }
        val login = Button(this).apply {
            text = "登录"
            setOnClickListener {
                if (account.text.isNullOrBlank() || password.text.isNullOrBlank()) {
                    Toast.makeText(this@MainActivity, "请输入账号和密码", Toast.LENGTH_SHORT).show()
                } else {
                    game.login(account.text.toString(), password.text.toString())
                    (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                        .hideSoftInputFromWindow(password.windowToken, 0)
                }
            }
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(account, LinearLayout.LayoutParams(240, 52))
            addView(password, LinearLayout.LayoutParams(240, 52))
            addView(login, LinearLayout.LayoutParams(180, 52))
        }
        val root = FrameLayout(this)
        root.addView(game, FrameLayout.LayoutParams(-1, -1))
        root.addView(form, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        setContentView(root)
    }
}
