package com.mir.mobile.map

/** Tile record aligned to Crystal Client/MirObjects/MapCode.cs CellInfo. */
data class CellInfo(
    var backImage:Int=0,
    var middleImage:Int=0,
    var frontImage:Int=0,
    var doorIndex:Int=0,
    var doorOffset:Int=0,
    var frontAnimationFrame:Int=0,
    var frontAnimationTick:Int=0,
    var middleAnimationFrame:Int=0,
    var middleAnimationTick:Int=0,
    var frontIndex:Int=0,
    var backIndex:Int=0,
    var middleIndex:Int=0,
    var tileAnimationImage:Int=0,
    var tileAnimationOffset:Int=0,
    var tileAnimationFrames:Int=0,
    var light:Int=0,
    var unknown:Int=0,
    val blockingObjects:MutableList<Boolean> = mutableListOf()
) {
    val fishingCell:Boolean get()=light in 100..119
    val walkable:Boolean get()=(backImage and 0x20000000)==0 && (frontImage and 0x8000)==0 && blockingObjects.none { it }
}