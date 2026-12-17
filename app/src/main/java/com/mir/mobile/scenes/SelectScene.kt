package com.mir.mobile.scenes
import com.mir.mobile.core.MirScene
data class CharacterEntry(val index:Int,val name:String,val classId:Int,val gender:Int,val level:Int=1)
class SelectScene(val characters:List<CharacterEntry>):MirScene(){
    var selectedIndex:Int=characters.firstOrNull()?.index?:-1
        private set
    fun select(index:Int){require(characters.any{it.index==index});selectedIndex=index}
    fun startGame(){require(selectedIndex>=0)
        // C.StartGame writes the selected character index as little-endian int32.
    }
}