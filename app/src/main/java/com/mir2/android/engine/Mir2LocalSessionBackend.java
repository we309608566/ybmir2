package com.mir2.android.engine;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Default deterministic backend backed by the in-process CM/SM protocol server. */
public final class Mir2LocalSessionBackend implements Mir2SessionBackend {
    private final Mir2LocalProtocolServer server;

    public Mir2LocalSessionBackend(Mir2LocalProtocolServer server) {
        if (server == null) throw new IllegalArgumentException("local protocol server is required");
        this.server = server;
    }

    private static Mir2SessionResponse adapt(Mir2LocalProtocolServer.Response response) {
        return new Mir2SessionResponse(response.ident, response.recog, response.param,
                response.tag, response.series, response.body);
    }

    @Override public Mir2SessionResponse exchange(int messageId, String body) {
        return adapt(server.exchange(messageId, body));
    }
    @Override public Mir2SessionResponse exchange(int messageId, int recog, String body) {
        return adapt(server.exchange(messageId, recog, body));
    }
    @Override public void reconnectAfterServerSelect() { server.reconnectAfterServerSelect(); }
    @Override public int certification() { return server.certification(); }
    @Override public void setSpawn(int x, int y) { server.setSpawn(x, y); }
    @Override public Mir2SessionResponse runLogin(String raw) { return adapt(server.runLogin(raw)); }
    @Override public Mir2SessionResponse[] acknowledgeLoginNotice() {
        Mir2LocalProtocolServer.Response[] source = server.acknowledgeLoginNotice();
        Mir2SessionResponse[] result = new Mir2SessionResponse[source.length];
        for (int index = 0; index < source.length; index++) result[index] = adapt(source[index]);
        return result;
    }
    @Override public Mir2SessionResponse attack(int messageId, int direction) {
        return adapt(server.attack(messageId, direction));
    }
    @Override public Mir2SessionResponse attack(
            int messageId, int tileX, int tileY, int direction) {
        return adapt(server.attack(messageId, tileX, tileY, direction));
    }
    @Override public Mir2SessionResponse move(int direction, boolean run,
                                               Mir2MapCollision collision) throws IOException {
        return adapt(server.move(direction, run, collision));
    }
    @Override public Mir2SessionResponse move(int direction, boolean run, int targetX, int targetY,
                                               Mir2MapCollision collision) throws IOException {
        return adapt(server.move(direction, run, targetX, targetY, collision));
    }
    @Override public boolean supportsRegistrationProfile() { return true; }
    @Override public Mir2SessionResponse registerAccountProfile(String[] fields) {
        return adapt(server.registerAccountProfile(fields));
    }
    @Override public void storeRegistrationProfile(String account, String[] fields) {
        server.storeRegistrationProfile(account, fields);
    }
    @Override public String[] registrationProfile(String account) { return server.registrationProfile(account); }
    @Override public List<String> trace() { return new ArrayList<>(server.trace()); }
}
