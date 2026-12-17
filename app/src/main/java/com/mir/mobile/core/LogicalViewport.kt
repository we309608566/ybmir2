package com.mir.mobile.core
import kotlin.math.min

data class ViewportRect(val x:Int,val y:Int,val width:Int,val height:Int,val scale:Float)
class LogicalViewport(private val designWidth:Int=CanvasSpec.DESIGN_WIDTH, private val designHeight:Int=CanvasSpec.DESIGN_HEIGHT) {
    fun calculate(screenWidth:Int,screenHeight:Int):ViewportRect {
        require(screenWidth>0 && screenHeight>0)
        val s=min(screenWidth.toFloat()/designWidth,screenHeight.toFloat()/designHeight)
        val w=(designWidth*s).toInt(); val h=(designHeight*s).toInt()
        return ViewportRect((screenWidth-w)/2,(screenHeight-h)/2,w,h,s)
    }
    fun toLogical(x:Float,y:Float,r:ViewportRect):Pair<Float,Float>? {
        if(x<r.x||y<r.y||x>=r.x+r.width||y>=r.y+r.height)return null
        return (x-r.x)/r.scale to (y-r.y)/r.scale
    }
}