package com.mir2.android.engine;

import java.io.IOException;
import java.util.List;

/** Default deterministic backend backed by the in-process CM/SM protocol server. */
final class Mir2LocalSessionBackend implements Mir2SessionBackend {
    private final Mir2LocalProtocolServer server;

    Mir2LocalSessionBackend(Mir2LocalProtocolServer server) {
        if (server == null) throw new IllegalArgumentException("local protocol server is required");
        this.server = server;
    }

    @Override public Mir2LocalProtocolServer.Response exchange(int messageId, String body) {
        return server.exchange(messageId, body);
    }

    @Override public Mir2LocalProtocolServer.Response exchange(int messageId, int recog, String body) {
        return server.exchange(messageId, recog, body);
    }

    @Override public void reconnectAfterServerSelect() { server.reconnectAfterServerSelect(); }
    @Override public int certification() { return server.certification(); }
    @Override public void setSpawn(int x, int y) { server.setSpawn(x, y); }
    @Override public Mir2LocalProtocolServer.Response runLogin(String raw) { return server.runLogin(raw); }
    @Override public Mir2LocalProtocolServer.Response[] acknowledgeLoginNotice() {
        return server.acknowledgeLoginNotice();
    }
    @Override public Mir2LocalProtocolServer.Response move(int direction, boolean run,
                                                            Mir2MapCollision collision) throws IOException {
        return server.move(direction, run, collision);
    }
    @Override public void storeRegistrationProfile(String account, String[] fields) {
        server.storeRegistrationProfile(account, fields);
    }
    @Override public String[] registrationProfile(String account) { return server.registrationProfile(account); }
    @Override public List<String> trace() { return server.trace(); }
}
