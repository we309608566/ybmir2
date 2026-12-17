package com.mir.mobile.scenes

import com.mir.mobile.core.MirScene
import com.mir.mobile.map.MapControl
import com.mir.mobile.map.MapReader
import com.mir.mobile.objects.PlayerObject
import java.io.File

/** First playable scene state: loads map data, sets player spawn and builds A* on the map. */
class GameScene(val map:MapControl,val user:PlayerObject):MirScene(){
    var pathFinder:com.mir.mobile.map.PathFinder?=null
        private set
    var musicName:String?=null
        private set
    fun onStartGame(mapFile:String,x:Int,y:Int,resourceRoot:File) {
        val file=File(resourceRoot,"Map/$mapFile")
        val data=MapReader.read(file)
        map.loadMap(data)
        user.mapX=x.coerceIn(0,data.width-1)
        user.mapY=y.coerceIn(0,data.height-1)
        map.player=user
        pathFinder=com.mir.mobile.map.PathFinder(data.width,data.height){ px,py -> map.emptyCell(px,py) }
        map.mapName=mapFile
        map.floorValid=false
    }
}