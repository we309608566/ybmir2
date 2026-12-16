package com.mir2.android.engine;

import java.io.IOException;
import java.util.List;

/**
 * Session-facing MIR2 gate contract. The session owns game-flow state while a backend
 * owns protocol exchange, gate transitions, account storage and authoritative responses.
 */
interface Mir2SessionBackend {
    Mir2LocalProtocolServer.Response exchange(int messageId, String body);
    Mir2LocalProtocolServer.Response exchange(int messageId, int recog, String body);
    void reconnectAfterServerSelect();
    int certification();
    void setSpawn(int x, int y);
    Mir2LocalProtocolServer.Response runLogin(String raw);
    Mir2LocalProtocolServer.Response[] acknowledgeLoginNotice();
    Mir2LocalProtocolServer.Response move(int direction, boolean run, Mir2MapCollision collision) throws IOException;
    void storeRegistrationProfile(String account, String[] fields);
    String[] registrationProfile(String account);
    List<String> trace();
}
