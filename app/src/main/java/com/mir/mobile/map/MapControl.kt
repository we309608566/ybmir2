package com.mir.mobile.map

import com.mir.mobile.core.CanvasSpec
import com.mir.mobile.objects.MirDirection
import com.mir.mobile.objects.PlayerObject
import com.mir.mobile.objects.delta

/** World map state. Draw pass order mirrors Crystal Client/MirObjects/MapControl.cs. */
class MapControl(width:Int,height:Int) {
    var width:Int=width
        private set
    var height:Int=height
        private set
    var cells=Array(height){Array(width){CellInfo()} }
        private set
    fun loadMap(data:MapReader.MapData) {
        width=data.width;height=data.height;cells=data.cells;floorValid=false
    }
    var floorValid=false
    var mapName=""
    var backgroundIndex=10
    var player:PlayerObject?=null
    fun cell(x:Int,y:Int):CellInfo?=if(x in 0 until width&&y in 0 until height) cells[y][x] else null
    fun emptyCell(x:Int,y:Int)=cell(x,y)?.walkable==true
    fun canWalk(dir:MirDirection):MirDirection? {
        val p=player?:return null
        val candidates=listOf(dir,dir.next(),dir.previous())
        return candidates.firstOrNull { d -> val (dx,dy)=d.delta();emptyCell(p.mapX+dx,p.mapY+dy) }
    }
    fun move(dir:MirDirection,run:Boolean) {
        val p=player?:return
        val actual=canWalk(dir)?:return
        val (dx,dy)=actual.delta()
        // If the second tile is blocked, downgrade the requested run to a one-cell walk.
        val doRun=run && p.canRun(actual,::cell,false,false)
        val steps=if(doRun)2 else 1
        p.direction=actual;p.running=doRun;p.mapX+=dx*steps;p.mapY+=dy*steps
    }
    fun drawFloor(){ if(floorValid)return
        // Floor cache invalidation and layer order: Back (even/even), Middle, Front.
        for(y in cells.indices)for(x in cells[y].indices){
            val c=cells[y][x]
            if(x%2==0&&y%2==0) drawBack(x,y,c)
            if(c.middleImage!=0) drawMiddle(x,y,c)
            if(c.frontImage!=0) drawFront(x,y,c)
        }
        floorValid=true
    }
    private fun drawBack(x:Int,y:Int,c:CellInfo){}
    private fun drawMiddle(x:Int,y:Int,c:CellInfo){ /* 48x32 or 96x64 frame size is validated by image metadata. */ }
    private fun drawFront(x:Int,y:Int,c:CellInfo){ val index=c.frontImage and 0x7fff; if(index<0) return }
    fun drawObjects(){
        // Ordered passes: behind FX, corpses, row tiles/objects, player body/head/wings,
        // target highlight, foreground FX, labels, speech, status and health bars.
    }
    fun drawLights(isDay:Boolean,isBlind:Boolean){ if(!isDay||isBlind){ /* L3 light surface, 11 intensity levels. */ } }
    companion object { const val CELL_W=CanvasSpec.CELL_WIDTH; const val CELL_H=CanvasSpec.CELL_HEIGHT }
}
private fun MirDirection.next():MirDirection=MirDirection.entries[(ordinal+1)%8]
private fun MirDirection.previous():MirDirection=MirDirection.entries[(ordinal+7)%8]