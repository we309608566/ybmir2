package com.mir.mobile.input

import com.mir.mobile.objects.MirDirection
import kotlin.math.atan2
import kotlin.math.sqrt

class VirtualPad(private val deadZone:Float=0.25f) {
    fun direction(dx:Float,dy:Float):MirDirection? {
        val len=sqrt(dx*dx+dy*dy); if(len<deadZone)return null
        val angle=((Math.toDegrees(atan2(dy.toDouble(),dx.toDouble()))+360.0)%360.0+22.5)%360.0
        return MirDirection.entries[((angle/45.0).toInt()+2)%8]
    }
}
class RunWalkToggle(var running:Boolean=false) { fun toggle(){running=!running} }
