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
    /** True only when the backend can persist all original registration profile fields. */
    default boolean supportsRegistrationProfile() { return false; }
    void storeRegistrationProfile(String account, String[] fields);
    String[] registrationProfile(String account);
    List<String> trace();
}
