package com.mir.mobile.core

import android.graphics.RectF

/** UI control geometry uses logical-canvas coordinates, not device coordinates. */
open class MirControl(var x:Float=0f,var y:Float=0f,var width:Float=0f,var height:Float=0f) {
    var visible=true
    var enabled=true
    var dirty=true
    val bounds get()=RectF(x,y,x+width,y+height)
    open fun hitTest(px:Float,py:Float)=visible&&enabled&&bounds.contains(px,py)
    open fun update(now:Long) {}
    open fun draw(batch:SpriteBatch) {}
}