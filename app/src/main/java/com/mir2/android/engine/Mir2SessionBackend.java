package com.mir2.android.engine;

import java.io.IOException;
import java.util.List;

/** Session-facing gate contract independent of the local server implementation. */
public interface Mir2SessionBackend {
    Mir2SessionResponse exchange(int messageId, String body);
    Mir2SessionResponse exchange(int messageId, int recog, String body);
    void reconnectAfterServerSelect();
    int certification();
    void setSpawn(int x, int y);
    Mir2SessionResponse runLogin(String raw);
    Mir2SessionResponse[] acknowledgeLoginNotice();
    Mir2SessionResponse move(int direction, boolean run, Mir2MapCollision collision) throws IOException;
    /** Sends a basic attack action; unsupported backends return null. */
    default Mir2SessionResponse attack(int messageId, int direction) throws IOException { return null; }
    /** True when the backend can submit the original fixed-layout registration payload. */
    default boolean supportsRegistrationProfile() { return false; }
    /** Sends CM_ADDNEWUSER with the original TUserEntry + TUserEntryAdd buffers. */
    default Mir2SessionResponse registerAccountProfile(String[] fields) {
        throw new UnsupportedOperationException("original registration payload is not supported");
    }
    void storeRegistrationProfile(String account, String[] fields);
    String[] registrationProfile(String account);
    List<String> trace();
}
