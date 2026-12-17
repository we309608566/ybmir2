package com.mir.mobile.scenes

import com.mir.mobile.core.MirScene
import com.mir.mobile.network.MirNetwork
import com.mir.mobile.network.ClientPacketId
import com.mir.mobile.network.CrystalPayload

/** Login scene protocol state; rendering controls are bound to the original library frames. */
class LoginScene(private val network:MirNetwork):MirScene() {
    enum class State { CONNECTING, WAITING_VERSION, READY, SUBMITTING, FAILED, SELECT }
    @Volatile var state=State.CONNECTING
        private set
    var account=""
    var password=""
    var characters:List<CharacterEntry> = emptyList()
        private set
    fun onConnected(){state=State.WAITING_VERSION;network.send(ClientPacketId.CLIENT_VERSION,CrystalPayload.clientVersion())}
    fun onVersionAccepted(){state=State.READY}
    fun login(){
        require(account.isNotBlank()&&password.isNotEmpty())
        state=State.SUBMITTING
        network.send(ClientPacketId.LOGIN,CrystalPayload.login(account,password))
    }
    fun onLoginFailed(){state=State.FAILED}
    fun onLoginSuccess(entries:List<CharacterEntry>){characters=entries;state=State.SELECT}
}