package com.mir.mobile.scenes

import com.mir.mobile.core.MirScene
import com.mir.mobile.network.MirNetwork

/** Login UI state machine; visual assets are supplied by Libraries at runtime. */
class LoginScene(private val network:MirNetwork):MirScene() {
    enum class State { CONNECTING, WAITING_VERSION, READY, SUBMITTING, FAILED }
    @Volatile var state=State.CONNECTING
        private set
    var account=""
    var password=""
    fun onConnected(){state=State.WAITING_VERSION}
    fun onVersionAccepted(){state=State.READY}
    fun login(){require(account.isNotBlank()&&password.isNotEmpty());state=State.SUBMITTING
        // Packet index/payload must use the exact Crystal ClientPackets.Login serializer.
    }
    fun onLoginFailed(){state=State.FAILED}
}