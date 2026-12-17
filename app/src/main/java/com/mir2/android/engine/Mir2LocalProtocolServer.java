package com.mir2.android.engine;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * In-process MIR2 mock gate/server. It accepts the same CM_* messages and emits
 * the corresponding SM_* messages over the original 6-bit #...! framing.
 */
public final class Mir2LocalProtocolServer {
    public static final int CM_QUERY_CHR = 100, CM_NEW_CHR = 101, CM_DEL_CHR = 102,
            CM_SEL_CHR = 103, CM_SELECT_SERVER = 104;
    public static final int CM_PROTOCOL = 2000, CM_ID_PASSWORD = 2001, CM_REGISTER_ACCOUNT = 2002, CM_CHANGE_PASSWORD = 2003;
    public static final int CM_QUERY_BAG_ITEMS = 81;
    public static final int CM_DROP_ITEM = 1000;
    public static final int CM_PICKUP = 1001, CM_OPEN_DOOR = 1002;
    public static final int CM_TAKE_ON_ITEM = 1003, CM_TAKE_OFF_ITEM = 1004;
    public static final int CM_EAT = 1006, CM_BUTCH = 1007;
    public static final int CM_DROP_GOLD = 1016;
    public static final int CM_SPELL = 3017;
    public static final int CM_CLICK_NPC = 1010, CM_MERCHANT_DIALOG_SELECT = 1011;
    public static final int CM_WALK = 3011, CM_RUN = 3013;
    public static final int CM_HIT = 3014, CM_HEAVY_HIT = 3015;
    public static final int SM_HIT = 14, SM_HEAVY_HIT = 15;
    public static final long DEFAULT_WALK_INTERVAL_MS = 600L, DEFAULT_RUN_INTERVAL_MS = 600L;
    public static final int CM_LOGIN_NOTICE_OK = 1018;
    public static final int SM_LOGON = 50, SM_NEW_MAP = 51, SM_MAP_DESCRIPTION = 54, SM_WALK = 11, SM_RUN = 13, SM_MOVE_FAIL = 28;
    public static final int SM_CERTIFICATION_SUCCESS = 500, SM_PASSWORD_FAIL = 503, SM_SEND_NOTICE = 658;
    // Original LegendOfMir2 Protocol.h response identifiers.
    public static final int SM_REGISTER_OK = 504, SM_REGISTER_FAIL = 505;
    public static final int SM_CHANGE_PASSWORD_OK = 506, SM_CHANGE_PASSWORD_FAIL = 507;
    public static final int SM_QUERY_CHR = 520, SM_START_PLAY = 525;
    public static final int SM_PASS_OK_SELECT_SERVER = 529, SM_SELECT_SERVER_OK = 530;

    private enum State { CONNECTED, AUTHENTICATED, RECONNECT_REQUIRED, SEL_GATE_CONNECTED, CHARACTER_SELECTED, IN_WORLD }
    private State state = State.CONNECTED;
    private int clientSequence = 1;
    private final Mir2ProtocolConnection controlConnection = new Mir2ProtocolConnection();
    private boolean protocolNegotiated;
    private int certification = 1357911;
    private int worldX = 2, worldY = 2, worldDirection = 4;
    private static final int[] DX = {0, 1, 1, 1, 0, -1, -1, -1};
    private static final int[] DY = {-1, -1, 0, 1, 1, 1, 0, -1};
    private String account = "";
    private String selectedCharacter = "";
    private int selectedJob, selectedDress, selectedHair, selectedWeapon, selectedGender;
    private final Map<String, List<String>> charactersByAccount = new HashMap<>();
    private final Map<String, String> accounts = new HashMap<>();
    private final Map<String, String[]> registrationProfiles = new HashMap<>();
    private final Map<String, Map<String, String>> characterDescriptorsByAccount = new HashMap<>();
    private final List<String> trace = new ArrayList<>();

    public synchronized void storeRegistrationProfile(String account, String[] fields) {
        if (account == null || fields == null || fields.length != 13) return;
        registrationProfiles.put(normalizeAccount(account), Arrays.copyOf(fields, fields.length));
    }

    /** Sends the exact binary CM_ADDNEWUSER request through the local protocol connection. */
    public synchronized Response registerAccountProfile(String[] fields) {
        if (fields == null || fields.length != 13 || fields[1] == null
                || fields[2] == null || !fields[1].equals(fields[2])) {
            return new Response(SM_REGISTER_FAIL, 0, "");
        }
        try {
            return exchangeEncoded(CM_REGISTER_ACCOUNT, Mir2RegistrationCodec.encode(fields));
        } catch (IllegalArgumentException failure) {
            return new Response(SM_REGISTER_FAIL, 0, "");
        }
    }

    private Response exchangeEncoded(int cmId, byte[] encodedBody) {
        byte[] frame = controlConnection.encodeRequest(cmId, 0, 0, 0, 0, encodedBody);
        byte[] payload = Mir2ProtocolCodec.framePayload(frame, true);
        if (payload.length < 16) throw new IllegalArgumentException("truncated binary CM request");
        int[] header = Mir2ProtocolCodec.decodeMessage(Arrays.copyOfRange(payload, 0, 16));
        if (header[1] != cmId) throw new IllegalStateException("binary CM frame identifier mismatch");
        byte[] requestBody = Arrays.copyOfRange(payload, 16, payload.length);
        String[] decoded = Mir2RegistrationCodec.decode(requestBody);
        Response response = handleRegistrationProfile(decoded);
        int sequence = frame[1] - '0';
        trace.add("#" + sequence + " CM_" + cmId + " binary-profile bytes="
                + requestBody.length + " -> SM_" + response.ident);
        byte[] responseHeader = Mir2ProtocolCodec.encodeMessage(response.ident,
                response.recog, response.param, response.tag, response.series);
        List<Mir2ProtocolPacket> packets = controlConnection.receive(
                Mir2ProtocolCodec.serverFrame(responseHeader));
        if (packets.size() != 1) throw new IllegalStateException("local binary response framing failed");
        Mir2ProtocolPacket packet = packets.get(0);
        return new Response(packet.ident, packet.recog, packet.param,
                packet.tag, packet.series, packet.bodyUtf8());
    }

    private Response handleRegistrationProfile(String[] decoded) {
        require(State.CONNECTED);
        if (!protocolNegotiated) return new Response(SM_REGISTER_FAIL, 0, "");
        String registeredAccount = normalizeAccount(decoded[0]);
        if (!validAccount(registeredAccount) || !validPassword(decoded[1])
                || accounts.containsKey(registeredAccount)) {
            return new Response(SM_REGISTER_FAIL, 0, "");
        }
        for (int required : new int[]{3, 4, 5, 6, 7, 8, 9}) {
            if (decoded[required] == null || decoded[required].trim().isEmpty()) {
                return new Response(SM_REGISTER_FAIL, 0, "");
            }
        }
        String[] stored = Arrays.copyOf(decoded, decoded.length);
        stored[0] = registeredAccount;
        accounts.put(registeredAccount, decoded[1]);
        storeRegistrationProfile(registeredAccount, stored);
        return new Response(SM_REGISTER_OK, 0, "");
    }

    public synchronized String[] registrationProfile(String account) {
        String[] fields = registrationProfiles.get(normalizeAccount(account));
        return fields == null ? null : Arrays.copyOf(fields, fields.length);
    }

    private List<String> charactersFor(String accountName) {
        return charactersByAccount.computeIfAbsent(accountName, ignored -> new ArrayList<>());
    }

    private Map<String, String> descriptorsFor(String accountName) {
        return characterDescriptorsByAccount.computeIfAbsent(accountName, ignored -> new HashMap<>());
    }

    public Mir2LocalProtocolServer() {
        charactersByAccount.put("111111", new ArrayList<>(Collections.singletonList("Hero")));
        Map<String, String> defaultDescriptors = new HashMap<>();
        defaultDescriptors.put("Hero", "0/0/1/0");
        characterDescriptorsByAccount.put("111111", defaultDescriptors);
        accounts.put("111111", "111111");
    }

    public synchronized Response exchange(int cmId, String body) {
        return exchange(cmId, 0, body);
    }

    public synchronized Response exchange(int cmId, int recog, String body) {
        byte[] encodedBody = body == null || body.isEmpty()
                ? new byte[0] : Mir2ProtocolCodec.encodeString(body);
        byte[] clientFrame = controlConnection.encodeRequest(cmId, recog, 0, 0, 0, encodedBody);
        byte[] requestPayload = Mir2ProtocolCodec.framePayload(clientFrame, true);
        if (requestPayload.length < 16) throw new IllegalArgumentException("truncated client request");
        int[] request = Mir2ProtocolCodec.decodeMessage(java.util.Arrays.copyOfRange(requestPayload, 0, 16));
        String requestBody = requestPayload.length > 16
                ? Mir2ProtocolCodec.decodeString(java.util.Arrays.copyOfRange(requestPayload, 16, requestPayload.length)) : "";
        if (request[1] != cmId) throw new IllegalStateException("CM frame identifier mismatch");
        int sequence = clientFrame[1] - '0';
        Response response = handle(request[1], request[0], requestBody);
        if (response == null) {
            trace.add("#" + sequence + " CM_" + cmId + " " + requestBody + " -> no response (protocol negotiation)");
            return new Response(0, 0, "");
        }
        byte[] responseHeader = Mir2ProtocolCodec.encodeMessage(response.ident, response.recog,
                response.param, response.tag, response.series);
        byte[] responseBody = response.body.isEmpty() ? new byte[0] : Mir2ProtocolCodec.encodeString(response.body);
        byte[] combined = new byte[responseHeader.length + responseBody.length];
        System.arraycopy(responseHeader, 0, combined, 0, responseHeader.length);
        System.arraycopy(responseBody, 0, combined, responseHeader.length, responseBody.length);
        List<Mir2ProtocolPacket> packets = controlConnection.receive(Mir2ProtocolCodec.serverFrame(combined));
        if (packets.size() != 1) throw new IllegalStateException("local transport did not yield exactly one response packet");
        Mir2ProtocolPacket packet = packets.get(0);
        String decodedBody = packet.bodyUtf8();
        trace.add("#" + sequence + " CM_" + cmId + " " + requestBody + " -> SM_" + packet.ident + " " + decodedBody);
        return new Response(packet.ident, packet.recog, packet.param, packet.tag, packet.series, decodedBody);
    }

    public synchronized Response runLogin(String raw) {
        if (state != State.CHARACTER_SELECTED || raw == null || !raw.startsWith("**")) {
            throw new IllegalStateException("RunLogin must follow successful character selection");
        }
        byte[] encodedRaw = Mir2ProtocolCodec.encodeString(raw);
        int sequence = nextClientSequence();
        byte[] framedRaw = Mir2ProtocolCodec.clientFrame(encodedRaw, sequence);
        String decodedRaw = Mir2ProtocolCodec.decodeString(Mir2ProtocolCodec.framePayload(framedRaw, true));
        String expected = "**" + account + "/" + selectedCharacter + "/" + certification + "/120040918/9";
        if (!expected.equals(decodedRaw)) throw new IllegalArgumentException("RunLogin certification mismatch");
        state = State.IN_WORLD;
        trace.add("#" + sequence + " RAW_RUN_LOGIN " + decodedRaw + " -> SM_SENDNOTICE");
        return serverResponse(SM_SEND_NOTICE, 0, "欢迎进入本地模拟服务器");
    }

    public synchronized int certification() { return certification; }

    /** Sets the mock RunGate spawn after checking the external map's collision grid. */
    public synchronized void setSpawn(int x, int y) {
        require(State.CHARACTER_SELECTED);
        if (x < 0 || y < 0) throw new IllegalArgumentException("spawn coordinates must be non-negative");
        worldX = x;
        worldY = y;
    }

    /** Models the gate reconnect after SM_SELECTSERVEROK before re-authentication. */
    public synchronized void reconnectAfterServerSelect() {
        require(State.RECONNECT_REQUIRED);
        state = State.SEL_GATE_CONNECTED;
        clientSequence = 1;
        controlConnection.reset();
        trace.add("GATE_RECONNECT -> SelGate:7100 (sequence reset to 1)");
    }

    public synchronized Response[] acknowledgeLoginNotice() {
        if (state != State.IN_WORLD) throw new IllegalStateException("login notice is not active");
        byte[] request = Mir2ProtocolCodec.encodeMessage(CM_LOGIN_NOTICE_OK, 0, 0, 0, 0);
        int sequence = nextClientSequence();
        byte[] framed = Mir2ProtocolCodec.clientFrame(request, sequence);
        int[] decoded = Mir2ProtocolCodec.decodeMessage(Mir2ProtocolCodec.framePayload(framed, true));
        if (decoded[1] != CM_LOGIN_NOTICE_OK) throw new IllegalStateException("invalid notice acknowledgement");
        trace.add("#" + sequence + " CM_" + decoded[1] + " -> SM_NEWMAP + SM_LOGON + SM_MAPDESCRIPTION");
        // Delphi/Go TDefaultMessage: SM_NEWMAP Recog=X, Param=Y, Tag=day brightness.
        Response map = serverResponse(SM_NEW_MAP, worldX, worldY, 0, 0, "Biqi");
        // Delphi-compatible 16-byte logon body: Feature, FeatureEx, Job, reserved.
        int feature = ((selectedDress & 0xff) << 24) | ((selectedHair & 0xff) << 16)
                | ((selectedWeapon & 0xff) << 8) | (selectedGender & 0xff);
        java.nio.ByteBuffer logonBody = java.nio.ByteBuffer.allocate(16)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN);
        logonBody.putInt(feature).putInt(0).putInt(selectedJob).putInt(0);
        Response logon = serverResponseBytes(SM_LOGON, 1, worldX, worldY, worldDirection, logonBody.array());
        // The original client decodes SM_MAPDESCRIPTION's body as map description text.
        Response mapDescription = serverResponse(SM_MAP_DESCRIPTION, 0, "Biqi");
        trace.add("SM_NEWMAP map=" + map.body + " x=" + map.recog + " y=" + map.param);
        trace.add("SM_LOGON actor=" + logon.recog + " x=" + logon.param
                + " y=" + logon.tag + " direction=" + logon.series);
        trace.add("SM_MAPDESCRIPTION " + mapDescription.body);
        return new Response[]{map, logon, mapDescription};
    }

    private static Response serverResponse(int ident, int recog, String body) {
        return serverResponse(ident, recog, 0, 0, 0, body);
    }

    private static Response serverResponseBytes(int ident, int recog, int param, int tag, int series, byte[] body) {
        byte[] header = Mir2ProtocolCodec.encodeMessage(ident, recog, param, tag, series);
        byte[] encodedBody = Mir2ProtocolCodec.encode6Bit(body == null ? new byte[0] : body);
        byte[] payload = new byte[header.length + encodedBody.length];
        System.arraycopy(header, 0, payload, 0, header.length);
        System.arraycopy(encodedBody, 0, payload, header.length, encodedBody.length);
        byte[] frame = Mir2ProtocolCodec.serverFrame(payload);
        byte[] decoded = Mir2ProtocolCodec.framePayload(frame, false);
        int[] fields = Mir2ProtocolCodec.decodeMessage(java.util.Arrays.copyOfRange(decoded, 0, 16));
        byte[] decodedBody = decoded.length > 16
                ? Mir2ProtocolCodec.decode6Bit(java.util.Arrays.copyOfRange(decoded, 16, decoded.length))
                : new byte[0];
        return new Response(fields[1], fields[0], fields[2], fields[3], fields[4],
                new String(decodedBody, StandardCharsets.ISO_8859_1));
    }

    private static Response serverResponse(int ident, int recog, int param, int tag, int series, String body) {
        byte[] header = Mir2ProtocolCodec.encodeMessage(ident, recog, param, tag, series);
        byte[] encodedBody = body == null || body.isEmpty() ? new byte[0] : Mir2ProtocolCodec.encodeString(body);
        byte[] payload = new byte[header.length + encodedBody.length];
        System.arraycopy(header, 0, payload, 0, header.length);
        System.arraycopy(encodedBody, 0, payload, header.length, encodedBody.length);
        byte[] frame = Mir2ProtocolCodec.serverFrame(payload);
        byte[] decoded = Mir2ProtocolCodec.framePayload(frame, false);
        int[] fields = Mir2ProtocolCodec.decodeMessage(java.util.Arrays.copyOfRange(decoded, 0, 16));
        String decodedBody = decoded.length > 16
                ? Mir2ProtocolCodec.decodeString(java.util.Arrays.copyOfRange(decoded, 16, decoded.length)) : "";
        return new Response(fields[1], fields[0], fields[2], fields[3], fields[4], decodedBody);
    }

    /** Compatibility entry point uses the mock server's current player tile. */
    public synchronized Response attack(int messageId, int direction) {
        return attack(messageId, worldX, worldY, direction);
    }

    /** Sends a source-layout Delphi CM_HIT/CM_HEAVYHIT request (x, y, direction). */
    public synchronized Response attack(int messageId, int tileX, int tileY, int direction) {
        require(State.IN_WORLD);
        if ((messageId != CM_HIT && messageId != CM_HEAVY_HIT)
                || tileX < 0 || tileY < 0 || direction < 0 || direction > 7) {
            throw new IllegalArgumentException("unsupported attack message, tile, or direction");
        }
        int sequence = nextClientSequence();
        int packedTile = (tileY << 16) | (tileX & 0xffff);
        byte[] request = Mir2ProtocolCodec.encodeMessage(messageId, packedTile, 0, direction, 0);
        byte[] framed = Mir2ProtocolCodec.clientFrame(request, sequence);
        int[] decoded = Mir2ProtocolCodec.decodeMessage(Mir2ProtocolCodec.framePayload(framed, true));
        if (decoded[0] != packedTile || decoded[1] != messageId
                || decoded[2] != 0 || decoded[3] != direction || decoded[4] != 0) {
            throw new IllegalStateException("invalid attack request frame");
        }
        worldDirection = direction;
        int responseId = messageId == CM_HEAVY_HIT ? SM_HEAVY_HIT : SM_HIT;
        Response response = serverResponse(responseId, 1, worldX, worldY, direction, "");
        trace.add("#" + sequence + " CM_" + messageId + " x=" + tileX + " y=" + tileY
                + " dir=" + direction + " -> SM_" + responseId + " +GOOD");
        return response;
    }

    /** Compatibility overload computes the Delphi destination from the mock server position. */
    public synchronized Response move(int direction, boolean run, Mir2MapCollision collision)
            throws java.io.IOException {
        if (direction < 0 || direction > 7) {
            throw new IllegalArgumentException("direction must be 0..7");
        }
        int steps = run ? 2 : 1;
        return move(direction, run, worldX + DX[direction] * steps,
                worldY + DY[direction] * steps, collision);
    }

    /** Sends Delphi CM_WALK/CM_RUN with MakeLong(targetX,targetY) in Recog. */
    public synchronized Response move(int direction, boolean run, int targetX, int targetY,
                                      Mir2MapCollision collision) throws java.io.IOException {
        require(State.IN_WORLD);
        if (direction < 0 || direction > 7 || targetX < 0 || targetY < 0 || collision == null) {
            throw new IllegalArgumentException("valid direction, destination tile, and collision map are required");
        }
        int cm = run ? CM_RUN : CM_WALK;
        int sm = run ? SM_RUN : SM_WALK;
        int packedTile = (targetY << 16) | (targetX & 0xffff);
        byte[] request = Mir2ProtocolCodec.encodeMessage(cm, packedTile, 0, direction, 0);
        int sequence = nextClientSequence();
        byte[] framed = Mir2ProtocolCodec.clientFrame(request, sequence);
        int[] decoded = Mir2ProtocolCodec.decodeMessage(Mir2ProtocolCodec.framePayload(framed, true));
        if (decoded[0] != packedTile || decoded[1] != cm
                || decoded[2] != 0 || decoded[3] != direction || decoded[4] != 0) {
            throw new IllegalStateException("invalid movement request frame");
        }
        int steps = run ? 2 : 1;
        int expectedX = worldX + DX[direction] * steps;
        int expectedY = worldY + DY[direction] * steps;
        if (targetX != expectedX || targetY != expectedY) {
            Response failed = serverResponse(SM_MOVE_FAIL, 1, worldX, worldY, worldDirection, "");
            trace.add("#" + sequence + " CM_" + cm + " invalid destination " + targetX + "," + targetY);
            trace.add("+FAIL");
            return failed;
        }
        int checkX = worldX, checkY = worldY;
        for (int i = 0; i < steps; i++) {
            checkX += DX[direction];
            checkY += DY[direction];
            if (!collision.canWalkAt(checkX * 48f + 24f, checkY * 32f + 16f)) {
                Response failed = serverResponse(SM_MOVE_FAIL, 1, worldX, worldY, worldDirection, "");
                trace.add("#" + sequence + " CM_" + cm + " dir=" + direction
                        + " -> SM_MOVEFAIL at " + worldX + "," + worldY);
                trace.add("+FAIL");
                return failed;
            }
        }
        worldX = targetX;
        worldY = targetY;
        worldDirection = direction;
        Response accepted = serverResponse(sm, 1, worldX, worldY, worldDirection, "");
        trace.add("#" + sequence + " CM_" + cm + " x=" + targetX + " y=" + targetY
                + " dir=" + direction + " -> SM_" + sm);
        trace.add("+GOOD");
        return accepted;
    }

    private Response handle(int ident, int recog, String body) {
        switch (ident) {
            case CM_PROTOCOL:
                require(State.CONNECTED);
                if (protocolNegotiated) throw new IllegalStateException("client protocol was already negotiated");
                if (recog != 120040918) throw new IllegalArgumentException("unsupported client protocol version");
                protocolNegotiated = true;
                return null;
            case CM_ID_PASSWORD:
                if (state != State.CONNECTED) throw new IllegalStateException("login already authenticated");
                if (!protocolNegotiated) throw new IllegalStateException("CM_PROTOCOL negotiation is required before login");
                String[] credentials = body.split("/", -1);
                String loginAccount = credentials.length == 2 ? normalizeAccount(credentials[0]) : "";
                if (credentials.length != 2 || !accounts.containsKey(loginAccount) || !accounts.get(loginAccount).equals(credentials[1])) {
                    return new Response(SM_PASSWORD_FAIL, 0, "");
                }
                account = loginAccount;
                state = State.AUTHENTICATED;
                return new Response(SM_PASS_OK_SELECT_SERVER, 0, "本地模拟区/1");
            case CM_REGISTER_ACCOUNT:
                require(State.CONNECTED);
                String[] registration = body.split("/", -1);
                String registeredAccount = registration.length == 2 ? normalizeAccount(registration[0]) : "";
                if (registration.length != 2 || !validAccount(registration[0]) || !validPassword(registration[1])
                        || accounts.containsKey(registeredAccount)) {
                    return new Response(SM_REGISTER_FAIL, 0, ""); // SM_NEWID_FAIL
                }
                accounts.put(registeredAccount, registration[1]);
                trace.add("MOCK_ACCOUNT_REGISTERED " + registeredAccount);
                return new Response(SM_REGISTER_OK, 0, ""); // SM_NEWID_SUCCESS
            case CM_CHANGE_PASSWORD:
                require(State.CONNECTED);
                // Original ClientSocket::OnChangePassword separates fields with TAB (0x09).
                String[] change = body.split("\\t", -1);
                String changedAccount = change.length == 3 ? normalizeAccount(change[0]) : "";
                if (change.length != 3 || !accounts.containsKey(changedAccount)
                        || !accounts.get(changedAccount).equals(change[1]) || !validPassword(change[2])) {
                    return new Response(SM_CHANGE_PASSWORD_FAIL, 0, ""); // SM_CHGPASSWD_FAIL
                }
                accounts.put(changedAccount, change[2]);
                trace.add("MOCK_PASSWORD_CHANGED " + changedAccount);
                return new Response(SM_CHANGE_PASSWORD_OK, 0, ""); // SM_CHGPASSWD_SUCCESS
            case CM_SELECT_SERVER:
                require(State.AUTHENTICATED);
                if (!"本地模拟区".equals(body)) throw new IllegalArgumentException("unknown mock server");
                state = State.RECONNECT_REQUIRED;
                return new Response(SM_SELECT_SERVER_OK, 0, "127.0.0.1/7000/" + certification);
            case CM_QUERY_CHR:
                require(State.SEL_GATE_CONNECTED);
                if (!(account + "/" + certification).equals(body)) {
                    throw new IllegalArgumentException("CM_QUERYCHR account/certification mismatch");
                }
                List<String> accountCharacters = charactersFor(account);
                Map<String, String> accountDescriptors = descriptorsFor(account);
                StringBuilder list = new StringBuilder("*");
                for (int i = 0; i < accountCharacters.size(); i++) {
                    if (i > 0) list.append("/");
                    String name = accountCharacters.get(i);
                    list.append(name).append("/").append(accountDescriptors.getOrDefault(name, "0/0/1/0"));
                }
                return new Response(SM_QUERY_CHR, 0, list.toString());
            case CM_NEW_CHR:
                require(State.SEL_GATE_CONNECTED);
                // The 10th-anniversary client sends account/name/hair/job/sex.
                String[] created = body.split("/", -1);
                if (created.length != 5 || !account.equals(created[0]) || created[1].trim().isEmpty()
                        || created[1].trim().length() > 14 || created[1].indexOf('/') >= 0
                        || charactersFor(account).size() >= 2 || charactersFor(account).contains(created[1].trim())) {
                    return new Response(522, 0, "");
                }
                String createdName = created[1].trim();
                int hair = parseNonNegative(created[2], -1);
                int job = parseNonNegative(created[3], -1);
                int gender = parseNonNegative(created[4], -1);
                if (hair < 0 || job < 0 || job > 2 || gender < 0 || gender > 1) {
                    return new Response(522, 0, "");
                }
                charactersFor(account).add(createdName);
                descriptorsFor(account).put(createdName, job + "/" + hair + "/1/" + gender);
                return new Response(521, 0, "");
            case CM_DEL_CHR:
                require(State.SEL_GATE_CONNECTED);
                if (!charactersFor(account).remove(body)) return new Response(524, 0, "");
                descriptorsFor(account).remove(body);
                return new Response(523, 0, "");
            case CM_SEL_CHR:
                require(State.SEL_GATE_CONNECTED);
                String[] selection = body.split("/", -1);
                if (selection.length != 2 || !account.equals(selection[0]) || !charactersFor(account).contains(selection[1])) {
                    throw new IllegalArgumentException("mock character not found");
                }
                selectedCharacter = selection[1];
                String[] descriptor = descriptorsFor(account).getOrDefault(selectedCharacter, "0/0/1/0").split("/");
                selectedJob = descriptor.length > 0 ? Math.max(0, Math.min(2, parseNonNegative(descriptor[0], 0))) : 0;
                selectedHair = descriptor.length > 1 ? parseNonNegative(descriptor[1], 0) : 0;
                // The third CM_QUERYCHR descriptor field is the character level,
                // not an equipped weapon index. No weapon is equipped in the mock seed.
                selectedWeapon = 0;
                selectedGender = descriptor.length > 3 ? Math.max(0, Math.min(1, parseNonNegative(descriptor[3], 0))) : 0;
                state = State.CHARACTER_SELECTED;
                clientSequence = 1; // New RunGate TCP connection starts its own sequence at 1.
                return new Response(SM_START_PLAY, 0, "127.0.0.1/7200");
            default:
                throw new IllegalArgumentException("unsupported client message: " + ident);
        }
    }

    private static String normalizeAccount(String value) {
        return value == null ? "" : value.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private static boolean validAccount(String value) {
        return value != null && value.matches("[A-Za-z0-9_]{3,10}");
    }

    private static boolean validPassword(String value) {
        return value != null && value.matches("[A-Za-z0-9_]{3,10}");
    }

    private static int parseNonNegative(String value, int fallback) {
        try {
            int parsed = Integer.parseInt(value);
            return parsed < 0 ? fallback : parsed;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private int nextClientSequence() {
        int current = clientSequence;
        clientSequence = current >= 9 ? 1 : current + 1;
        return current;
    }

    private void require(State expected) {
        if (state != expected) throw new IllegalStateException("protocol state " + state + ", expected " + expected);
    }

    public synchronized List<String> trace() {
        return Collections.unmodifiableList(new ArrayList<>(trace));
    }

    public static final class Response {
        public final int ident;
        public final int recog;
        public final int param, tag, series;
        public final String body;
        Response(int ident, int recog, String body) { this(ident, recog, 0, 0, 0, body); }
        Response(int ident, int recog, int param, int tag, int series, String body) {
            this.ident = ident;
            this.recog = recog;
            this.param = param;
            this.tag = tag;
            this.series = series;
            this.body = body == null ? "" : body;
        }
    }
}
