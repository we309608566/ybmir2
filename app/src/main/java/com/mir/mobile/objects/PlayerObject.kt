package com.mir.mobile.objects

import com.mir.mobile.core.CanvasSpec
import com.mir.mobile.map.CellInfo

enum class MirDirection { UP,UP_RIGHT,RIGHT,DOWN_RIGHT,DOWN,DOWN_LEFT,LEFT,UP_LEFT }
class PlayerObject(var mapX:Int,var mapY:Int) {
    var direction=MirDirection.DOWN
    var running=false
    var sprinting=false
    var lastRunTime=0L
    var offsetX=0f; var offsetY=0f
    fun canRun(dir:MirDirection,cell:(Int,Int)->CellInfo?,overweight:Boolean,horseOrSprint:Boolean):Boolean {
        if(overweight)return false
        val (dx,dy)=dir.delta()
        if(cell(mapX+dx,mapY+dy)?.walkable!=true)return false
        if(cell(mapX+dx*2,mapY+dy*2)?.walkable!=true)return false
        if((horseOrSprint||sprinting)&&cell(mapX+dx*3,mapY+dy*3)?.walkable!=true)return false
        return true
    }
    fun movementPixels(frames:Int,frame:Int,steps:Int):Pair<Int,Int> {
        val (dx,dy)=direction.delta(); val n=frames.coerceAtLeast(1)
        fun even(v:Int)=v%2+v
        val x=even((dx*CanvasSpec.CELL_WIDTH*steps*(frame+1)/n))
        val y=even((dy*CanvasSpec.CELL_HEIGHT*steps*(frame+1)/n))
        return x to y
    }
    fun tickRunTimeout(now:Long) { if(now-lastRunTime>899)running=false }
}
fun MirDirection.delta():Pair<Int,Int> = when(this) {
    MirDirection.UP->0 to -1; MirDirection.UP_RIGHT->1 to -1; MirDirection.RIGHT->1 to 0; MirDirection.DOWN_RIGHT->1 to 1
    MirDirection.DOWN->0 to 1; MirDirection.DOWN_LEFT->-1 to 1; MirDirection.LEFT->-1 to 0; MirDirection.UP_LEFT->-1 to -1
}