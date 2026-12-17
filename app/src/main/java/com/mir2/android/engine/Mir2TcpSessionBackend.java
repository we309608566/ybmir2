package com.mir2.android.engine;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Configurable blocking TCP implementation of the MIR2 session contract.
 *
 * The caller must invoke this backend from a worker thread. Login-gate and
 * RunGate addresses are learned from the corresponding server responses;
 * only the initial login-gate address is supplied by configuration.
 */
public final class Mir2TcpSessionBackend implements Mir2SessionBackend, AutoCloseable {
    private final Mir2TcpProtocolTransport transport = new Mir2TcpProtocolTransport();
    private final String loginHost;
    private final int loginPort;
    private final int connectTimeoutMs;
    private final int responseTimeoutMs;
    private final List<String> trace = new ArrayList<>();
    private String gateHost;
    private int gatePort;
    private String runHost;
    private int runPort;
    private int certification;
    private boolean protocolVersionSent;
    private Mir2SessionResponse pendingNewMap;
    private final List<Mir2SessionResponse> pendingServerEvents = new ArrayList<>();

    public Mir2TcpSessionBackend(String loginHost, int loginPort) {
        this(loginHost, loginPort, 5000, 10000);
    }

    public Mir2TcpSessionBackend(String loginHost, int loginPort,
                                 int connectTimeoutMs, int responseTimeoutMs) {
        if (loginHost == null || loginHost.trim().isEmpty()) {
            throw new IllegalArgumentException("login gate host is required");
        }
        if (loginPort < 1 || loginPort > 65535
                || connectTimeoutMs < 1 || responseTimeoutMs < 1) {
            throw new IllegalArgumentException("invalid TCP gate configuration");
        }
        this.loginHost = loginHost.trim();
        this.loginPort = loginPort;
        this.connectTimeoutMs = connectTimeoutMs;
        this.responseTimeoutMs = responseTimeoutMs;
        this.gateHost = this.loginHost;
        this.gatePort = loginPort;
    }

    private void connectIfNeeded() throws IOException {
        if (!transport.isConnected()) {
            transport.connect(gateHost, gatePort, connectTimeoutMs, responseTimeoutMs);
            trace.add("TCP_CONNECTED " + gateHost + ":" + gatePort);
        }
    }

    /** The original client sends CM_PROTOCOL immediately after opening the login connection. */
    private void ensureProtocolVersionSent() throws IOException {
        if (!protocolVersionSent) {
            transport.sendRequest(Mir2LocalProtocolServer.CM_PROTOCOL, 120040918,
                    0, 0, 0, new byte[0]);
            protocolVersionSent = true;
            trace.add("CM_PROTOCOL version=120040918");
        }
    }

    @Override public synchronized Mir2SessionResponse exchange(int messageId, String body) {
        return exchange(messageId, 0, body);
    }

    @Override public synchronized Mir2SessionResponse exchange(int messageId, int recog, String body) {
        try {
            connectIfNeeded();
            byte[] encodedBody = body == null || body.isEmpty()
                    ? new byte[0] : Mir2ProtocolCodec.encodeString(body);
            // CM_PROTOCOL is a one-way version negotiation. The first ordinary
            // request also guarantees it was sent, covering register/change-password
            // actions that can happen before the user attempts a login.
            if (messageId == Mir2LocalProtocolServer.CM_PROTOCOL) {
                if (!protocolVersionSent) {
                    transport.sendRequest(messageId, recog, 0, 0, 0, encodedBody);
                    protocolVersionSent = true;
                    trace.add("CM_PROTOCOL version=" + recog);
                }
                return response(0, 0, 0, 0, 0, "");
            }
            ensureProtocolVersionSent();
            List<Mir2ProtocolPacket> packets = transport.exchangeRequest(
                    messageId, recog, 0, 0, 0, encodedBody, responseTimeoutMs);
            Mir2SessionResponse result = firstResponse(packets, "CM_" + messageId);
            trace.add("CM_" + messageId + " -> SM_" + result.ident);
            if (messageId == Mir2LocalProtocolServer.CM_SELECT_SERVER) {
                Endpoint endpoint = parseEndpoint(result.body, "SelGate");
                gateHost = endpoint.host;
                gatePort = endpoint.port;
                certification = endpoint.certification;
            } else if (messageId == Mir2LocalProtocolServer.CM_SEL_CHR) {
                Endpoint endpoint = parseEndpoint(result.body, "RunGate");
                runHost = endpoint.host;
                runPort = endpoint.port;
            }
            return result;
        } catch (IOException failure) {
            protocolVersionSent = false;
            throw new IllegalStateException("MIR2 TCP exchange failed for CM_" + messageId, failure);
        }
    }

    @Override public synchronized void reconnectAfterServerSelect() {
        try {
            transport.close();
            // CM_PROTOCOL negotiates the protocol on each gate connection, not
            // just once per account session. SelGate is a new TCP stream.
            protocolVersionSent = false;
            if (gateHost == null || gatePort < 1) {
                throw new IOException("SelGate endpoint was not supplied by SM_SELECTSERVEROK");
            }
            transport.connect(gateHost, gatePort, connectTimeoutMs, responseTimeoutMs);
            trace.add("TCP_RECONNECTED SelGate " + gateHost + ":" + gatePort);
        } catch (IOException failure) {
            throw new IllegalStateException("unable to reconnect to SelGate", failure);
        }
    }

    @Override public synchronized int certification() {
        return certification;
    }

    /** RunGate chooses the authoritative spawn; the MAP collision grid is client-side only. */
    @Override public void setSpawn(int x, int y) {
        if (x < 0 || y < 0) throw new IllegalArgumentException("spawn coordinates must be non-negative");
    }

    @Override public synchronized Mir2SessionResponse runLogin(String raw) {
        if (raw == null || !raw.startsWith("**")) {
            throw new IllegalArgumentException("invalid RunLogin payload");
        }
        try {
            if (runHost == null || runPort < 1) {
                throw new IOException("RunGate endpoint was not supplied by SM_STARTPLAY");
            }
            transport.close();
            protocolVersionSent = false;
            pendingNewMap = null;
            pendingServerEvents.clear();
            transport.connect(runHost, runPort, connectTimeoutMs, responseTimeoutMs);
            // RunGate is a new TCP connection and requires its own CM_PROTOCOL negotiation.
            ensureProtocolVersionSent();
            List<Mir2ProtocolPacket> packets = transport.exchangeRawRequestUntil(
                    Mir2ProtocolCodec.encodeString(raw), responseTimeoutMs,
                    Mir2LocalProtocolServer.SM_SEND_NOTICE);
            Mir2SessionResponse notice = null;
            for (Mir2ProtocolPacket packet : packets) {
                Mir2SessionResponse message = adapt(packet);
                if (message.ident == Mir2LocalProtocolServer.SM_NEW_MAP) {
                    pendingNewMap = message;
                } else if (message.ident == Mir2LocalProtocolServer.SM_SEND_NOTICE) {
                    notice = message;
                } else {
                    queueServerEvent(message);
                }
            }
            if (pendingNewMap == null || notice == null || pendingNewMap.body.isEmpty()) {
                throw new IOException("RunGate login omitted SM_NEWMAP or SM_SEND_NOTICE");
            }
            trace.add("RAW_RUN_LOGIN -> SM_NEWMAP + SM_SEND_NOTICE");
            return notice;
        } catch (IOException failure) {
            protocolVersionSent = false;
            throw new IllegalStateException("MIR2 RunGate login failed", failure);
        }
    }

    @Override public synchronized Mir2SessionResponse[] acknowledgeLoginNotice() {
        try {
            List<Mir2ProtocolPacket> packets = transport.exchangeRequestUntil(
                    Mir2LocalProtocolServer.CM_LOGIN_NOTICE_OK, 0, 0, 0, 0,
                    new byte[0], responseTimeoutMs, Mir2LocalProtocolServer.SM_LOGON);
            Mir2SessionResponse logon = null;
            Mir2SessionResponse mapDescription = null;
            for (Mir2ProtocolPacket packet : packets) {
                Mir2SessionResponse message = adapt(packet);
                if (message.ident == Mir2LocalProtocolServer.SM_NEW_MAP && pendingNewMap == null) {
                    pendingNewMap = message;
                } else if (message.ident == Mir2LocalProtocolServer.SM_LOGON) {
                    logon = message;
                } else if (message.ident == Mir2LocalProtocolServer.SM_MAP_DESCRIPTION) {
                    mapDescription = message;
                } else {
                    queueServerEvent(message);
                }
            }
            if (pendingNewMap == null || logon == null || pendingNewMap.body.isEmpty()) {
                throw new IOException("RunGate notice acknowledgement omitted map or logon");
            }
            // SM_LOGON completes entry into the world. SM_MAPDESCRIPTION may
            // arrive in a later TCP packet; the background event pump owns that
            // asynchronous update, so do not hold the login transition open for it.
            Mir2SessionResponse[] result = mapDescription == null
                    ? new Mir2SessionResponse[]{pendingNewMap, logon}
                    : new Mir2SessionResponse[]{pendingNewMap, logon, mapDescription};
            if (mapDescription != null && mapDescription.recog < -1) {
                throw new IOException("RunGate map description contains an invalid music identifier");
            }
            pendingNewMap = null;
            trace.add("CM_LOGIN_NOTICE_OK -> SM_NEWMAP + SM_LOGON + SM_MAPDESCRIPTION");
            return result;
        } catch (IOException failure) {
            protocolVersionSent = false;
            throw new IllegalStateException("MIR2 RunGate start sequence failed", failure);
        }
    }

    /** Legacy overload retained for callers that have not supplied a destination tile. */
    @Override public Mir2SessionResponse move(
            int direction, boolean run, Mir2MapCollision collision) throws IOException {
        throw new IllegalArgumentException("Delphi CM_WALK/CM_RUN requires the destination tile");
    }

    /** Sends Delphi SendActMsg fields: Recog=MakeLong(targetX,targetY), Tag=direction. */
    @Override public synchronized Mir2SessionResponse move(
            int direction, boolean run, int targetX, int targetY,
            Mir2MapCollision collision) throws IOException {
        if (direction < 0 || direction > 7 || targetX < 0 || targetY < 0
                || targetX > 0xffff || targetY > 0xffff || collision == null) {
            throw new IllegalArgumentException("direction, destination tile (unsigned 16-bit), and collision map are required");
        }
        int message = run ? Mir2LocalProtocolServer.CM_RUN : Mir2LocalProtocolServer.CM_WALK;
        int localAction = run ? Mir2LocalProtocolServer.SM_RUN : Mir2LocalProtocolServer.SM_WALK;
        int packedTile = (targetY << 16) | (targetX & 0xffff);
        // Delphi starts the local player's walk/run action immediately. SM_WALK/SM_RUN
        // are broadcast for other actors only; a failed local step arrives separately as SM_MOVEFAIL.
        transport.sendRequest(message, packedTile, 0, direction, 0, new byte[0]);
        trace.add("CM_" + message + " x=" + targetX + " y=" + targetY
                + " dir=" + direction + " -> local movement started");
        return new Mir2SessionResponse(localAction, 0, targetX, targetY, direction, "");
    }

    /** Compatibility entry point; new world calls must supply the current tile. */
    @Override public Mir2SessionResponse attack(int messageId, int direction) throws IOException {
        return attack(messageId, 0, 0, direction);
    }

    /**
     * Sends the original Delphi CM_HIT/CM_HEAVYHIT fields (x, y, direction).
     * The client starts its own attack animation immediately; ClMain only applies
     * the corresponding SM_HIT-family messages to actors other than the local player.
     * Therefore this request is deliberately one-way and must not wait for a self ACK.
     */
    @Override public synchronized Mir2SessionResponse attack(
            int messageId, int tileX, int tileY, int direction) throws IOException {
        if ((messageId != Mir2LocalProtocolServer.CM_HIT
                && messageId != Mir2LocalProtocolServer.CM_HEAVY_HIT)
                || tileX < 0 || tileY < 0 || tileX > 0xffff || tileY > 0xffff
                || direction < 0 || direction > 7) {
            throw new IllegalArgumentException("unsupported attack message, unsigned 16-bit tile, or direction");
        }
        int localAction = messageId == Mir2LocalProtocolServer.CM_HEAVY_HIT
                ? Mir2LocalProtocolServer.SM_HEAVY_HIT : Mir2LocalProtocolServer.SM_HIT;
        int packedTile = (tileY << 16) | (tileX & 0xffff);
        transport.sendRequest(messageId, packedTile, 0, direction, 0, new byte[0]);
        trace.add("CM_" + messageId + " x=" + tileX + " y=" + tileY
                + " dir=" + direction + " -> local action started");
        // This is a local action-start result, not a server-authoritative damage ACK.
        return new Mir2SessionResponse(localAction, 0, tileX, tileY, direction, "");
    }

    /** Requests a fresh authoritative bag snapshot using Delphi CM_QUERY_BAG_ITEMS. */
    @Override public synchronized void queryBagItems() throws IOException {
        transport.sendRequest(Mir2LocalProtocolServer.CM_QUERY_BAG_ITEMS, 0, 0, 0, 0, new byte[0]);
        trace.add("CM_QUERY_BAG_ITEMS -> awaiting SM_BAG_ITEMS");
    }

    /** Sends Delphi CMTakeOnItem: Recog=MakeIndex, Param=equipment slot. */
    @Override public synchronized void takeOnItem(int makeIndex, int slot) throws IOException {
        if (makeIndex <= 0 || slot < 0 || slot > 0xffff) {
            throw new IllegalArgumentException("invalid equipment item or slot");
        }
        transport.sendRequest(Mir2LocalProtocolServer.CM_TAKE_ON_ITEM, makeIndex, slot, 0, 0,
                new byte[0]);
        trace.add("CM_TAKEONITEM makeIndex=" + makeIndex + " slot=" + slot);
    }

    /** Sends Delphi CMTakeOffItem: Param=equipment slot. */
    @Override public synchronized void takeOffItem(int slot) throws IOException {
        if (slot < 0 || slot > 0xffff) throw new IllegalArgumentException("invalid equipment slot");
        transport.sendRequest(Mir2LocalProtocolServer.CM_TAKE_OFF_ITEM, 0, slot, 0, 0,
                new byte[0]);
        trace.add("CM_TAKEOFFITEM slot=" + slot);
    }

    /** Sends Delphi CMEAT: Recog=MakeIndex. */
    @Override public synchronized void useItem(int makeIndex) throws IOException {
        if (makeIndex <= 0) throw new IllegalArgumentException("invalid item MakeIndex");
        transport.sendRequest(Mir2LocalProtocolServer.CM_EAT, makeIndex, 0, 0, 0, new byte[0]);
        trace.add("CMEAT makeIndex=" + makeIndex);
    }

    /** Sends Delphi CMDropGold: Recog=amount. */
    @Override public synchronized void dropGold(int amount) throws IOException {
        if (amount <= 0) throw new IllegalArgumentException("gold drop amount must be positive");
        transport.sendRequest(Mir2LocalProtocolServer.CM_DROP_GOLD, amount, 0, 0, 0, new byte[0]);
        trace.add("CMDROPGOLD amount=" + amount);
    }

    /** Sends Delphi CMOpenDoor: Recog=door ID, Param=tile X, Tag=tile Y. */
    @Override public synchronized void openDoor(int doorId, int tileX, int tileY) throws IOException {
        if (doorId < 0 || tileX < 0 || tileY < 0
                || tileX > 0xffff || tileY > 0xffff) {
            throw new IllegalArgumentException("invalid door ID or map coordinates");
        }
        transport.sendRequest(Mir2ProtocolMessageIds.CM_OPEN_DOOR,
                doorId, tileX, tileY, 0, new byte[0]);
        trace.add("CMOPENDOOR id=" + doorId + " tile=" + tileX + "," + tileY);
    }

    /** Sends Delphi CMDropItem: Recog=MakeIndex, Param=quantity. */
    @Override public synchronized void dropItem(int makeIndex, int quantity) throws IOException {
        if (makeIndex <= 0 || quantity <= 0 || quantity > 0xffff) {
            throw new IllegalArgumentException("invalid item drop MakeIndex or quantity");
        }
        transport.sendRequest(Mir2LocalProtocolServer.CM_DROP_ITEM, makeIndex, quantity, 0, 0,
                new byte[0]);
        trace.add("CMDROPITEM makeIndex=" + makeIndex + " quantity=" + quantity);
    }

    /** Sends Delphi's one-way CM_PICKUP; inventory/drop changes arrive as later SM events. */
    @Override public synchronized void pickup() throws IOException {
        transport.sendRequest(Mir2LocalProtocolServer.CM_PICKUP, 0, 0, 0, 0, new byte[0]);
        trace.add("CM_PICKUP -> nearby server-owned ground item");
    }

    /** Delphi CM_SPELL wire layout: Param=magic ID, Tag=target X, Series=target Y. */
    @Override public synchronized void castSpell(int magicId, int targetX, int targetY)
            throws IOException {
        if (magicId <= 0 || magicId > 0xffff || targetX < 0 || targetX > 0xffff
                || targetY < 0 || targetY > 0xffff) {
            throw new IllegalArgumentException("spell ID and target coordinates must fit unsigned 16-bit fields");
        }
        transport.sendRequest(Mir2LocalProtocolServer.CM_SPELL,
                0, magicId, targetX, targetY, new byte[0]);
        trace.add("CM_SPELL id=" + magicId + " target=" + targetX + "," + targetY);
    }

    /** Sends Delphi's one-way CM_CLICKNPC request for a nearby server-owned NPC. */
    @Override public synchronized void clickNpc(int npcId) throws IOException {
        if (npcId <= 0) throw new IllegalArgumentException("NPC ID must be positive");
        transport.sendRequest(Mir2LocalProtocolServer.CM_CLICK_NPC, npcId, 0, 0, 0, new byte[0]);
        trace.add("CM_CLICKNPC id=" + npcId + " -> awaiting SM_MERCHANTSAY");
    }

    /** Delphi TMerchant.UserSelect: Param1 is NPC object ID and Msg is the clicked link tag. */
    @Override public synchronized void selectMerchantDialog(int npcId, String tag)
            throws IOException {
        if (npcId <= 0) throw new IllegalArgumentException("NPC ID must be positive");
        if (tag == null || tag.trim().isEmpty() || tag.length() > 1024) {
            throw new IllegalArgumentException("merchant dialog tag must be 1..1024 characters");
        }
        transport.sendRequest(Mir2ProtocolMessageIds.CM_MERCHANT_DIALOG_SELECT,
                npcId, 0, 0, 0, Mir2ProtocolCodec.encode6Bit(
                        tag.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        trace.add("CM_MERCHANTDLGSELECT npc=" + npcId + " tag=" + tag);
    }

    @Override public synchronized void queryMerchantSellPrice(int makeIndex) throws IOException {
        transport.sendRequest(Mir2ProtocolMessageIds.CM_MERCHANT_QUERY_SELL_PRICE,
                makeIndex, 0, 0, 0, new byte[0]);
        trace.add("CM_MERCHANTQUERYPPRICE makeIndex=" + makeIndex);
    }

    @Override public synchronized void sellMerchantItem(int makeIndex) throws IOException {
        transport.sendRequest(Mir2ProtocolMessageIds.CM_USER_SELL_ITEM,
                makeIndex, 0, 0, 0, new byte[0]);
        trace.add("CM_USERSELLITEM makeIndex=" + makeIndex);
    }

    @Override public synchronized void buyMerchantItem(int npcId, int makeIndex, String itemName)
            throws IOException {
        if (npcId <= 0) throw new IllegalArgumentException("NPC ID must be positive");
        if (itemName == null || itemName.trim().isEmpty() || itemName.length() > 128) {
            throw new IllegalArgumentException("merchant item name must be 1..128 characters");
        }
        int low = makeIndex & 0xffff;
        int high = (makeIndex >>> 16) & 0xffff;
        transport.sendRequest(Mir2ProtocolMessageIds.CM_USER_BUY_ITEM, npcId, low, high, 0,
                Mir2ProtocolCodec.encodeString(itemName));
        trace.add("CM_USERBUYITEM npc=" + npcId + " makeIndex=" + makeIndex + " name=" + itemName);
    }

    @Override public synchronized void getMerchantDetailItems(int npcId, int offset, String menuName)
            throws IOException {
        if (npcId <= 0) throw new IllegalArgumentException("NPC ID must be positive");
        if (offset < 0 || offset > 0xffff) throw new IllegalArgumentException("detail offset must fit uint16");
        if (menuName == null || menuName.trim().isEmpty() || menuName.length() > 128) {
            throw new IllegalArgumentException("merchant menu name must be 1..128 characters");
        }
        transport.sendRequest(Mir2ProtocolMessageIds.CM_USER_GET_DETAIL_ITEM,
                npcId, offset, 0, 0, Mir2ProtocolCodec.encodeString(menuName));
        trace.add("CM_USERGETDETAILITEM npc=" + npcId + " offset=" + offset + " menu=" + menuName);
    }

    @Override public synchronized void queryMerchantRepairCost(int makeIndex) throws IOException {
        transport.sendRequest(Mir2ProtocolMessageIds.CM_MERCHANT_QUERY_REPAIR_COST,
                makeIndex, 0, 0, 0, new byte[0]);
        trace.add("CM_MERCHANTQUERYREPAIRCOST makeIndex=" + makeIndex);
    }

    @Override public synchronized void repairMerchantItem(int makeIndex) throws IOException {
        transport.sendRequest(Mir2ProtocolMessageIds.CM_USER_REPAIR_ITEM,
                makeIndex, 0, 0, 0, new byte[0]);
        trace.add("CM_USERREPAIRITEM makeIndex=" + makeIndex);
    }

    @Override public boolean supportsRegistrationProfile() { return true; }

    @Override public synchronized Mir2SessionResponse registerAccountProfile(String[] fields) {
        try {
            connectIfNeeded();
            ensureProtocolVersionSent();
            byte[] encodedBody = Mir2RegistrationCodec.encode(fields);
            List<Mir2ProtocolPacket> packets = transport.exchangeRequest(
                    Mir2LocalProtocolServer.CM_REGISTER_ACCOUNT, 0, 0, 0, 0,
                    encodedBody, responseTimeoutMs);
            Mir2SessionResponse result = firstResponse(packets, "CM_ADDNEWUSER");
            trace.add("CM_ADDNEWUSER binary-profile -> SM_" + result.ident);
            return result;
        } catch (IOException failure) {
            protocolVersionSent = false;
            throw new IllegalStateException("MIR2 TCP registration exchange failed", failure);
        }
    }

    @Override public void storeRegistrationProfile(String account, String[] fields) {
        // Registration profile fields are sent as part of the original account form.
        // There is no client-side profile database in a remote gate session.
    }

    @Override public String[] registrationProfile(String account) {
        return null;
    }

    private void queueServerEvent(Mir2SessionResponse message) {
        if (pendingServerEvents.size() == 512) pendingServerEvents.remove(0);
        pendingServerEvents.add(message);
    }

    /** Drains non-transition SM packets received during the login handshake or event polling. */
    public synchronized List<Mir2SessionResponse> drainServerEvents() {
        List<Mir2SessionResponse> result = new ArrayList<>(pendingServerEvents);
        pendingServerEvents.clear();
        return Collections.unmodifiableList(result);
    }

    /**
     * Polls the active RunGate stream for unsolicited world events.
     * Invoke only from a worker thread; a normal poll timeout is an empty result.
     */
    @Override public synchronized List<Mir2SessionResponse> pollServerEvents(int timeoutMs)
            throws IOException {
        if (timeoutMs < 1 || timeoutMs > 60000) {
            throw new IllegalArgumentException("event poll timeout must be in 1..60000 ms");
        }
        if (!transport.isConnected() || !pendingServerEvents.isEmpty()) return drainServerEvents();
        long deadlineNanos = System.nanoTime()
                + java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        while (pendingServerEvents.isEmpty()) {
            long remainingNanos = deadlineNanos - System.nanoTime();
            if (remainingNanos <= 0) break;
            long remainingMs = Math.max(1L,
                    java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(remainingNanos));
            int readTimeout = (int) Math.min(60000L, remainingMs);
            try {
                // TCP may return only part of a frame. Continue until a complete
                // protocol packet arrives or the overall poll deadline expires.
                for (Mir2ProtocolPacket packet : transport.readPackets(readTimeout)) {
                    queueServerEvent(adapt(packet));
                }
            } catch (SocketTimeoutException expectedPollTimeout) {
                break;
            }
        }
        return drainServerEvents();
    }

    @Override public synchronized List<String> trace() {
        return Collections.unmodifiableList(new ArrayList<>(trace));
    }

    @Override public void close() {
        // Do not acquire the backend monitor here: a request may be blocked in
        // a synchronized exchange while waiting for the peer. The transport's
        // close path is intentionally able to close the socket concurrently,
        // unblocking that read immediately during Activity teardown.
        try {
            transport.close();
        } catch (IOException ignored) {
            // Closing an already-failed socket is best-effort cleanup.
        }
    }

    private Mir2SessionResponse responseWithIdent(List<Mir2ProtocolPacket> packets,
                                                    int expectedIdent, int alternateIdent,
                                                    String operation) throws IOException {
        if (packets == null || packets.isEmpty()) {
            throw new SocketTimeoutException(operation + " returned no complete response packet");
        }
        Mir2SessionResponse response = null;
        for (Mir2ProtocolPacket packet : packets) {
            Mir2SessionResponse message = adapt(packet);
            if ((message.ident == expectedIdent || message.ident == alternateIdent) && response == null) {
                response = message;
            } else {
                queueServerEvent(message);
            }
        }
        if (response == null) {
            throw new IOException(operation + " omitted movement response SM_"
                    + expectedIdent + " or SM_" + alternateIdent);
        }
        return response;
    }

    private Mir2SessionResponse firstResponse(List<Mir2ProtocolPacket> packets, String operation)
            throws IOException {
        if (packets == null || packets.isEmpty()) {
            throw new SocketTimeoutException(operation + " returned no complete response packet");
        }
        Mir2SessionResponse response = adapt(packets.get(0));
        // A single TCP read may contain the request acknowledgement plus nearby-world updates.
        // Preserve every extra SM packet instead of silently discarding it.
        for (int i = 1; i < packets.size(); i++) queueServerEvent(adapt(packets.get(i)));
        return response;
    }

    static Mir2SessionResponse adapt(Mir2ProtocolPacket packet) {
        if (hasOptionalDelphiActorName(packet.ident)) {
            byte[] encodedBody = packet.encodedBodyBytes();
            int descriptorEncodedLength = Mir2ProtocolCodec.encode6Bit(new byte[8]).length;
            int descriptorLength = Math.min(descriptorEncodedLength, encodedBody.length);
            byte[] descriptor = Mir2ProtocolCodec.decode6Bit(
                    java.util.Arrays.copyOfRange(encodedBody, 0, descriptorLength));
            String suffix = encodedBody.length > descriptorLength
                    ? Mir2ProtocolCodec.decodeString(java.util.Arrays.copyOfRange(
                            encodedBody, descriptorLength, encodedBody.length))
                    : "";
            String body = new String(descriptor, java.nio.charset.StandardCharsets.ISO_8859_1) + suffix;
            return response(packet.ident, packet.recog, packet.param, packet.tag, packet.series, body);
        }
        // SM_LOGON carries a packed binary feature block, not UTF-8 text.
        boolean binaryBody = packet.ident == Mir2LocalProtocolServer.SM_LOGON
                || Mir2ProtocolMessageIds.hasBinaryBody(packet.ident);
        String body = binaryBody
                ? new String(packet.bodyBytes(), java.nio.charset.StandardCharsets.ISO_8859_1)
                : packet.bodyUtf8();
        return response(packet.ident, packet.recog, packet.param, packet.tag, packet.series, body);
    }

    private static boolean hasOptionalDelphiActorName(int ident) {
        return ident == Mir2ProtocolMessageIds.SM_TURN
                || ident == Mir2ProtocolMessageIds.SM_BACKSTEP
                || ident == Mir2ProtocolMessageIds.SM_SPACE_MOVE_SHOW
                || ident == Mir2ProtocolMessageIds.SM_SPACE_MOVE_SHOW_2;
    }

    private static Mir2SessionResponse response(int ident, int recog, int param,
                                                int tag, int series, String body) {
        return new Mir2SessionResponse(ident, recog, param, tag, series, body);
    }

    private static Endpoint parseEndpoint(String value, String role) throws IOException {
        if (value == null) throw new IOException(role + " endpoint is missing");
        String[] fields = value.trim().split("/", -1);
        if (fields.length < 2 || fields[0].isEmpty()) {
            throw new IOException("invalid " + role + " endpoint response: " + value);
        }
        try {
            int port = Integer.parseInt(fields[1]);
            int cert = fields.length > 2 && !fields[2].isEmpty()
                    ? Integer.parseInt(fields[2]) : 0;
            if (port < 1 || port > 65535) throw new NumberFormatException("port out of range");
            return new Endpoint(fields[0], port, cert);
        } catch (NumberFormatException invalid) {
            throw new IOException("invalid " + role + " endpoint response: " + value, invalid);
        }
    }

    private static final class Endpoint {
        final String host;
        final int port;
        final int certification;
        Endpoint(String host, int port, int certification) {
            this.host = host;
            this.port = port;
            this.certification = certification;
        }
    }
}
