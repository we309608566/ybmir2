package com.mir.mobile.core

import com.mir.mobile.network.WirePacket
import java.util.concurrent.CopyOnWriteArrayList

abstract class MirScene {
    val controls=CopyOnWriteArrayList<MirControl>()
    open fun update(now:Long) { controls.forEach { it.update(now) } }
    open fun draw(batch:SpriteBatch) { controls.filter { it.visible }.forEach { it.draw(batch) } }
    open fun processPacket(packet:WirePacket) {}
    open fun dispose() { controls.clear() }
    companion object { @Volatile var activeScene:MirScene?=null }
}