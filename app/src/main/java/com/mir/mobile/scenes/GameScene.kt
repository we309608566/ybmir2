package com.mir.mobile.scenes
import com.mir.mobile.core.MirScene
import com.mir.mobile.map.MapControl
import com.mir.mobile.objects.PlayerObject
class GameScene(val map:MapControl,val user:PlayerObject):MirScene(){
    fun onStartGame(mapFile:String,x:Int,y:Int){
        user.mapX=x;user.mapY=y
        // MapReader.LoadMap and map metadata bind here once exact .map variant is implemented.
    }
}