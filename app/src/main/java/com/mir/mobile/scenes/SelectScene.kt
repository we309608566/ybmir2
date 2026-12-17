package com.mir.mobile.scenes
import com.mir.mobile.core.MirScene
data class CharacterEntry(val index:Int,val name:String,val classId:Int,val gender:Int)
class SelectScene(val characters:List<CharacterEntry>):MirScene(){
    var selectedIndex:Int=characters.firstOrNull()?.index?:-1
        private set
    fun select(index:Int){require(characters.any{it.index==index});selectedIndex=index}
    fun startGame(){require(selectedIndex>=0)
        // C.StartGame payload will be serialized from Shared/ClientPackets.cs.
    }
}