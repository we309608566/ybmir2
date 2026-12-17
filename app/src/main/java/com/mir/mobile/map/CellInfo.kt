package com.mir.mobile.map

data class CellInfo(var backImage:Int=0,var middleImage:Int=0,var frontImage:Int=0,var doorOffset:Int=0,val blockingObjects:MutableList<Boolean> = mutableListOf()) {
    val walkable:Boolean get()=(backImage and 0x20000000)==0 && (frontImage and 0x8000)==0 && blockingObjects.none { it }
}