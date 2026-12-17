package com.mir2.android.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;

public class Mir2TcpSessionBackendTest {
    @Test public void rejectsMovementAndAttackCoordinatesOutsideUnsigned16BitFields() throws Exception {
        Mir2TcpSessionBackend backend = new Mir2TcpSessionBackend("127.0.0.1", 7000);
        try {
            try {
                backend.move(2, false, 65536, 10, null);
                org.junit.Assert.fail("movement X must fit the packed unsigned 16-bit tile");
            } catch (IllegalArgumentException expected) { }
            try {
                backend.move(2, true, 10, 65536, null);
                org.junit.Assert.fail("movement Y must fit the packed unsigned 16-bit tile");
            } catch (IllegalArgumentException expected) { }
            try {
                backend.attack(Mir2LocalProtocolServer.CM_HIT, 65536, 10, 2);
                org.junit.Assert.fail("attack X must fit the packed unsigned 16-bit tile");
            } catch (IllegalArgumentException expected) { }
            try {
                backend.attack(Mir2LocalProtocolServer.CM_HEAVY_HIT, 10, 65536, 2);
                org.junit.Assert.fail("attack Y must fit the packed unsigned 16-bit tile");
            } catch (IllegalArgumentException expected) { }
        } finally {
            backend.close();
        }
    }

    @Test public void decodesOptionalDelphiActorNameAfterPackedCharDesc() {
        byte[] descriptor = new byte[] { 18, 0, 27, 0, 9, 0, 0, 0 };
        byte[] encodedDescriptor = Mir2ProtocolCodec.encode6Bit(descriptor);
        byte[] encodedName = Mir2ProtocolCodec.encodeString("249/Guard\\description");
        byte[] header = Mir2ProtocolCodec.encodeMessage(
                Mir2ProtocolMessageIds.SM_TURN, 8100, 12, 34, 5);
        byte[] payload = new byte[header.length + encodedDescriptor.length + encodedName.length];
        System.arraycopy(header, 0, payload, 0, header.length);
        System.arraycopy(encodedDescriptor, 0, payload, header.length, encodedDescriptor.length);
        System.arraycopy(encodedName, 0, payload, header.length + encodedDescriptor.length,
                encodedName.length);

        Mir2SessionResponse decoded = Mir2TcpSessionBackend.adapt(
                Mir2ProtocolPacket.decode(payload));
        assertEquals(8 + "249/Guard\\description".length(), decoded.body.length());
        assertEquals(new String(descriptor, java.nio.charset.StandardCharsets.ISO_8859_1),
                decoded.body.substring(0, 8));
        assertEquals("249/Guard\\description", decoded.body.substring(8));
    }

    @Test public void preservesAndDecodesBinaryRunGateMagicFireTargetRecognition() {
        byte[] targetId = new byte[] { 4, 3, 2, 1 };
        byte[] header = Mir2ProtocolCodec.encodeMessage(
                Mir2ProtocolMessageIds.SM_MAGIC_FIRE, 99, 12, 13, 0x0602);
        byte[] encodedBody = Mir2ProtocolCodec.encode6Bit(targetId);
        byte[] payload = new byte[header.length + encodedBody.length];
        System.arraycopy(header, 0, payload, 0, header.length);
        System.arraycopy(encodedBody, 0, payload, header.length, encodedBody.length);

        Mir2SessionResponse decoded = Mir2TcpSessionBackend.adapt(
                Mir2ProtocolPacket.decode(payload));
        assertEquals(new String(targetId, java.nio.charset.StandardCharsets.ISO_8859_1),
                decoded.body);
        Mir2MagicFireEventDecoder.Event event = Mir2MagicFireEventDecoder.decode(decoded);
        assertEquals(99, event.casterId);
        assertEquals(2, event.effectType);
        assertEquals(6, event.effectNumber);
        assertEquals(12, event.targetX);
        assertEquals(13, event.targetY);
        assertEquals(0x01020304, event.targetId);
        assertEquals(0, event.renderEffectType());
    }

    @Test public void preservesPackedDelphiMovementBodyBytesWithoutUtf8Replacement() {
        byte[] rawBody = new byte[] { 0x01, (byte) 0x80, 0x00, 0x7f,
                (byte) 0xfe, 0x11, 0x22, 0x33 };
        byte[] header = Mir2ProtocolCodec.encodeMessage(
                Mir2ProtocolMessageIds.SM_WALK, 77, 12, 34, 4);
        byte[] encodedBody = Mir2ProtocolCodec.encode6Bit(rawBody);
        byte[] payload = new byte[header.length + encodedBody.length];
        System.arraycopy(header, 0, payload, 0, header.length);
        System.arraycopy(encodedBody, 0, payload, header.length, encodedBody.length);

        Mir2SessionResponse decoded = Mir2TcpSessionBackend.adapt(
                Mir2ProtocolPacket.decode(payload));
        assertEquals(Mir2ProtocolMessageIds.SM_WALK, decoded.ident);
        assertEquals(new String(rawBody, java.nio.charset.StandardCharsets.ISO_8859_1),
                decoded.body);
        assertTrue(Mir2ProtocolMessageIds.hasBinaryBody(Mir2ProtocolMessageIds.SM_SPACE_MOVE_SHOW));
        assertTrue(Mir2ProtocolMessageIds.hasBinaryBody(Mir2ProtocolMessageIds.SM_SPACE_MOVE_SHOW_2));
        assertFalse(Mir2ProtocolMessageIds.hasBinaryBody(Mir2ProtocolMessageIds.SM_SPELL));
        assertTrue(Mir2ProtocolMessageIds.hasBinaryBody(Mir2ProtocolMessageIds.SM_STRUCK));
        assertTrue(Mir2ProtocolMessageIds.hasBinaryBody(Mir2ProtocolMessageIds.SM_MAGIC_FIRE));
        assertTrue(Mir2ProtocolMessageIds.hasBinaryBody(Mir2ProtocolMessageIds.SM_ABILITY));
        assertTrue(!Mir2ProtocolMessageIds.hasBinaryBody(Mir2ProtocolMessageIds.SM_ITEM_SHOW));
    }


    @Test public void negotiatesBeforePreLoginPasswordChangeAndUsesTabSeparators() throws Exception {
        try (ServerSocket listener = new ServerSocket(0)) {
            AtomicReference<Throwable> serverFailure = new AtomicReference<>();
            Thread server = new Thread(() -> {
                try (Socket peer = listener.accept()) {
                    byte[] protocol = readClientFrame(peer.getInputStream());
                    assertEquals(Mir2LocalProtocolServer.CM_PROTOCOL, requestHeader(protocol)[1]);
                    assertEquals(120040918, requestHeader(protocol)[0]);
                    byte[] change = readClientFrame(peer.getInputStream());
                    assertEquals(Mir2LocalProtocolServer.CM_CHANGE_PASSWORD, requestHeader(change)[1]);
                    assertEquals("tester" + String.valueOf((char) 9) + "oldpass"
                                    + String.valueOf((char) 9) + "newpass",
                            requestBody(change));
                    writeResponse(peer.getOutputStream(), Mir2LocalProtocolServer.SM_CHANGE_PASSWORD_OK, 0, "");
                } catch (Throwable failure) {
                    serverFailure.set(failure);
                }
            });
            server.start();
            Mir2TcpSessionBackend backend = new Mir2TcpSessionBackend(
                    "127.0.0.1", listener.getLocalPort(), 2000, 1500);
            try {
                Mir2SessionResponse response = backend.exchange(
                        Mir2LocalProtocolServer.CM_CHANGE_PASSWORD,
                        "tester" + String.valueOf((char) 9) + "oldpass"
                                + String.valueOf((char) 9) + "newpass");
                assertEquals(Mir2LocalProtocolServer.SM_CHANGE_PASSWORD_OK, response.ident);
            } finally {
                backend.close();
                server.join(2000);
            }
            if (serverFailure.get() != null) throw new AssertionError(serverFailure.get());
        }
    }

    @Test public void sendsTcpAttackAndPreservesInterleavedWorldEvents() throws Exception {
        try (ServerSocket listener = new ServerSocket(0)) {
            AtomicReference<Throwable> serverFailure = new AtomicReference<>();
            Thread server = new Thread(() -> {
                try (Socket peer = listener.accept()) {
                    InputStream in = peer.getInputStream();
                    OutputStream out = peer.getOutputStream();
                    assertEquals(Mir2LocalProtocolServer.CM_PROTOCOL,
                            requestHeader(readClientFrame(in))[1]);
                    byte[] attack = readClientFrame(in);
                    int[] header = requestHeader(attack);
                    assertEquals(Mir2LocalProtocolServer.CM_HIT, header[1]);
                    assertEquals((121 * 65536) + 120, header[0]);
                    assertEquals(0, header[2]);
                    assertEquals(3, header[3]);
                    assertEquals(0, header[4]);

                    writeResponse(out, Mir2ProtocolMessageIds.SM_MAP_DESCRIPTION, 0, "Biqi");
                    byte[] heavyAttack = readClientFrame(in);
                    int[] heavyHeader = requestHeader(heavyAttack);
                    assertEquals(Mir2LocalProtocolServer.CM_HEAVY_HIT, heavyHeader[1]);
                    assertEquals((123 * 65536) + 122, heavyHeader[0]);
                    assertEquals(0, heavyHeader[2]);
                    assertEquals(5, heavyHeader[3]);
                    assertEquals(0, heavyHeader[4]);

                    byte[] openDoor = readClientFrame(in);
                    int[] doorHeader = requestHeader(openDoor);
                    assertEquals(Mir2ProtocolMessageIds.CM_OPEN_DOOR, doorHeader[1]);
                    assertEquals(5, doorHeader[0]);
                    assertEquals(12, doorHeader[2]);
                    assertEquals(34, doorHeader[3]);
                    assertEquals(0, doorHeader[4]);
                    while (in.read() != -1) { }
                } catch (Throwable failure) {
                    serverFailure.set(failure);
                }
            });
            server.start();
            Mir2TcpSessionBackend backend = new Mir2TcpSessionBackend(
                    "127.0.0.1", listener.getLocalPort(), 2000, 1500);
            try {
                backend.exchange(Mir2LocalProtocolServer.CM_PROTOCOL, 120040918, "");
                Mir2SessionResponse response = backend.attack(
                        Mir2LocalProtocolServer.CM_HIT, 120, 121, 3);
                assertEquals(Mir2LocalProtocolServer.SM_HIT, response.ident);
                assertEquals(120, response.param);
                assertEquals(121, response.tag);
                assertEquals(3, response.series);
                java.util.List<Mir2SessionResponse> queued = backend.pollServerEvents(10);
                assertEquals(1, queued.size());
                assertEquals(Mir2ProtocolMessageIds.SM_MAP_DESCRIPTION, queued.get(0).ident);
                assertEquals("Biqi", queued.get(0).body);
                Mir2SessionResponse heavy = backend.attack(
                        Mir2LocalProtocolServer.CM_HEAVY_HIT, 122, 123, 5);
                assertEquals(Mir2LocalProtocolServer.SM_HEAVY_HIT, heavy.ident);
                assertEquals(122, heavy.param);
                assertEquals(123, heavy.tag);
                assertEquals(5, heavy.series);
                backend.openDoor(5, 12, 34);
            } finally {
                backend.close();
                server.join(2000);
            }
            if (serverFailure.get() != null) throw new AssertionError(serverFailure.get());
        }
    }

    @Test public void sendsOriginalBinaryRegistrationBuffersToLoginGate() throws Exception {
        String[] fields = {
                "profile01", "secret1", "secret1", "Test User", "ID123456",
                "1990/01/01", "First question", "First answer",
                "Second question", "Second answ", "1234567890",
                "123456789012345", "user@example.test"
        };
        byte[] expectedBody = Mir2RegistrationCodec.encode(fields);
        try (ServerSocket listener = new ServerSocket(0)) {
            AtomicReference<Throwable> serverFailure = new AtomicReference<>();
            Thread server = new Thread(() -> {
                try (Socket peer = listener.accept()) {
                    byte[] protocolFrame = readClientFrame(peer.getInputStream());
                    int[] protocolHeader = requestHeader(protocolFrame);
                    assertEquals(Mir2LocalProtocolServer.CM_PROTOCOL, protocolHeader[1]);
                    assertEquals(120040918, protocolHeader[0]);

                    byte[] frame = readClientFrame(peer.getInputStream());
                    byte[] payload = Mir2ProtocolCodec.framePayload(frame, true);
                    int[] header = Mir2ProtocolCodec.decodeMessage(
                            java.util.Arrays.copyOfRange(payload, 0, 16));
                    assertEquals(Mir2LocalProtocolServer.CM_REGISTER_ACCOUNT, header[1]);
                    assertTrue(java.util.Arrays.equals(expectedBody,
                            java.util.Arrays.copyOfRange(payload, 16, payload.length)));
                    writeResponse(peer.getOutputStream(), Mir2LocalProtocolServer.SM_REGISTER_OK, 0, "");
                } catch (Throwable failure) {
                    serverFailure.set(failure);
                }
            });
            server.start();
            Mir2TcpSessionBackend backend = new Mir2TcpSessionBackend(
                    "127.0.0.1", listener.getLocalPort(), 2000, 1500);
            try {
                assertTrue(backend.supportsRegistrationProfile());
                assertEquals(Mir2LocalProtocolServer.SM_REGISTER_OK,
                        backend.registerAccountProfile(fields).ident);
            } finally {
                backend.close();
                server.join(2000);
            }
            if (serverFailure.get() != null) throw new AssertionError(serverFailure.get());
        }
    }

    @Test public void negotiatesProtocolThenAuthenticatesOnTheConfiguredLoginGate() throws Exception {
        try (ServerSocket listener = new ServerSocket(0)) {
            AtomicReference<Throwable> serverFailure = new AtomicReference<>();
            Thread server = new Thread(() -> {
                try (Socket peer = listener.accept()) {
                    InputStream in = peer.getInputStream();
                    byte[] protocolFrame = readClientFrame(in);
                    assertEquals('1', protocolFrame[1]);
                    int[] protocolHeader = Mir2ProtocolCodec.decodeMessage(
                            Mir2ProtocolCodec.framePayload(protocolFrame, true));
                    assertEquals(Mir2LocalProtocolServer.CM_PROTOCOL, protocolHeader[1]);
                    assertEquals(120040918, protocolHeader[0]);

                    byte[] loginFrame = readClientFrame(in);
                    assertEquals('2', loginFrame[1]);
                    byte[] loginPayload = Mir2ProtocolCodec.framePayload(loginFrame, true);
                    int[] loginHeader = Mir2ProtocolCodec.decodeMessage(
                            java.util.Arrays.copyOfRange(loginPayload, 0, 16));
                    assertEquals(Mir2LocalProtocolServer.CM_ID_PASSWORD, loginHeader[1]);
                    assertEquals("tester/secret", Mir2ProtocolCodec.decodeString(
                            java.util.Arrays.copyOfRange(loginPayload, 16, loginPayload.length)));

                    byte[] responseHeader = Mir2ProtocolCodec.encodeMessage(
                            Mir2LocalProtocolServer.SM_PASS_OK_SELECT_SERVER, 0, 0, 0, 0);
                    byte[] responseBody = Mir2ProtocolCodec.encodeString("zones");
                    byte[] payload = new byte[responseHeader.length + responseBody.length];
                    System.arraycopy(responseHeader, 0, payload, 0, responseHeader.length);
                    System.arraycopy(responseBody, 0, payload, responseHeader.length, responseBody.length);
                    OutputStream out = peer.getOutputStream();
                    out.write(Mir2ProtocolCodec.serverFrame(payload));
                    out.flush();
                } catch (Throwable failure) {
                    serverFailure.set(failure);
                }
            });
            server.start();

            Mir2TcpSessionBackend backend = new Mir2TcpSessionBackend(
                    "127.0.0.1", listener.getLocalPort(), 2000, 1500);
            try {
                Mir2SessionResponse negotiation = backend.exchange(
                        Mir2LocalProtocolServer.CM_PROTOCOL, 120040918, "");
                assertEquals(0, negotiation.ident);
                Mir2SessionResponse login = backend.exchange(
                        Mir2LocalProtocolServer.CM_ID_PASSWORD, "tester/secret");
                assertEquals(Mir2LocalProtocolServer.SM_PASS_OK_SELECT_SERVER, login.ident);
                assertEquals("zones", login.body);
                assertTrue(backend.trace().size() >= 3);
            } finally {
                backend.close();
                server.join(2000);
            }
            if (serverFailure.get() != null) throw new AssertionError(serverFailure.get());
        }
    }


    @Test public void reconnectsAndRenegotiatesAfterRequestTimeout() throws Exception {
        try (ServerSocket listener = new ServerSocket(0)) {
            listener.setSoTimeout(4000);
            AtomicReference<Throwable> serverFailure = new AtomicReference<>();
            Thread server = new Thread(() -> {
                try {
                    try (Socket first = listener.accept()) {
                        InputStream in = first.getInputStream();
                        assertEquals(Mir2LocalProtocolServer.CM_PROTOCOL,
                                requestHeader(readClientFrame(in))[1]);
                        assertEquals(Mir2LocalProtocolServer.CM_CHANGE_PASSWORD,
                                requestHeader(readClientFrame(in))[1]);
                        // Wait for the client to retire the timed-out stream before accepting retry.
                        while (in.read() != -1) { }
                    }
                    try (Socket second = listener.accept()) {
                        InputStream in = second.getInputStream();
                        assertEquals(Mir2LocalProtocolServer.CM_PROTOCOL,
                                requestHeader(readClientFrame(in))[1]);
                        assertEquals(Mir2LocalProtocolServer.CM_CHANGE_PASSWORD,
                                requestHeader(readClientFrame(in))[1]);
                        writeResponse(second.getOutputStream(),
                                Mir2LocalProtocolServer.SM_CHANGE_PASSWORD_OK, 0, "");
                    }
                } catch (Throwable failure) {
                    serverFailure.set(failure);
                }
            });
            server.start();
            Mir2TcpSessionBackend backend = new Mir2TcpSessionBackend(
                    "127.0.0.1", listener.getLocalPort(), 2000, 100);
            try {
                boolean timedOut = false;
                try {
                    backend.exchange(Mir2LocalProtocolServer.CM_CHANGE_PASSWORD, "tester\\told\\tnew");
                } catch (IllegalStateException expected) {
                    timedOut = expected.getCause() instanceof java.net.SocketTimeoutException;
                }
                assertTrue("first gate request should time out", timedOut);
                Mir2SessionResponse retry = backend.exchange(
                        Mir2LocalProtocolServer.CM_CHANGE_PASSWORD, "tester\\told\\tnew");
                assertEquals(Mir2LocalProtocolServer.SM_CHANGE_PASSWORD_OK, retry.ident);
            } finally {
                backend.close();
                server.join(3000);
            }
            if (serverFailure.get() != null) throw new AssertionError(serverFailure.get());
        }
    }

    @Test public void routesLoginThroughSelGateAndRunGateUsingServerEndpoints() throws Exception {
        try (ServerSocket loginGate = new ServerSocket(0);
             ServerSocket selGate = new ServerSocket(0);
             ServerSocket runGate = new ServerSocket(0)) {
            loginGate.setSoTimeout(3000);
            selGate.setSoTimeout(3000);
            runGate.setSoTimeout(3000);
            AtomicReference<Throwable> serverFailure = new AtomicReference<>();
            Thread server = new Thread(() -> {
                try {
                    try (Socket peer = loginGate.accept()) {
                        InputStream in = peer.getInputStream();
                        assertEquals(Mir2LocalProtocolServer.CM_PROTOCOL,
                                requestHeader(readClientFrame(in))[1]);
                        assertEquals(Mir2LocalProtocolServer.CM_ID_PASSWORD,
                                requestHeader(readClientFrame(in))[1]);
                        writeResponse(peer.getOutputStream(),
                                Mir2LocalProtocolServer.SM_PASS_OK_SELECT_SERVER, 0, "zones");
                        byte[] select = readClientFrame(in);
                        assertEquals(Mir2LocalProtocolServer.CM_SELECT_SERVER, requestHeader(select)[1]);
                        assertEquals("ZoneA", requestBody(select));
                        writeResponse(peer.getOutputStream(),
                                Mir2LocalProtocolServer.SM_SELECT_SERVER_OK, 0,
                                "127.0.0.1/" + selGate.getLocalPort() + "/24680");
                    }
                    try (Socket peer = selGate.accept()) {
                        InputStream in = peer.getInputStream();
                        // A fresh SelGate stream must negotiate protocol version again.
                        assertEquals(Mir2LocalProtocolServer.CM_PROTOCOL,
                                requestHeader(readClientFrame(in))[1]);
                        byte[] query = readClientFrame(in);
                        assertEquals(Mir2LocalProtocolServer.CM_QUERY_CHR, requestHeader(query)[1]);
                        assertEquals("tester/24680", requestBody(query));
                        writeResponse(peer.getOutputStream(),
                                Mir2LocalProtocolServer.SM_QUERY_CHR, 0, "*Hero/0/0/1/0");
                        byte[] selectCharacter = readClientFrame(in);
                        assertEquals(Mir2LocalProtocolServer.CM_SEL_CHR, requestHeader(selectCharacter)[1]);
                        assertEquals("tester/Hero", requestBody(selectCharacter));
                        writeResponse(peer.getOutputStream(),
                                Mir2LocalProtocolServer.SM_START_PLAY, 0,
                                "127.0.0.1/" + runGate.getLocalPort());
                    }
                    try (Socket peer = runGate.accept()) {
                        InputStream runIn = peer.getInputStream();
                        // RunGate is a new connection: negotiate before the headerless RunLogin.
                        byte[] runProtocol = readClientFrame(runIn);
                        assertEquals(Mir2LocalProtocolServer.CM_PROTOCOL, requestHeader(runProtocol)[1]);
                        assertEquals(120040918, requestHeader(runProtocol)[0]);
                        byte[] raw = readClientFrame(runIn);
                        assertEquals('2', raw[1]);
                        assertEquals("**tester/Hero/24680/120040918/9",
                                Mir2ProtocolCodec.decodeString(Mir2ProtocolCodec.framePayload(raw, true)));
                        // The server sends map/ability/item state before the notice.
                        writeResponse(peer.getOutputStream(), Mir2LocalProtocolServer.SM_NEW_MAP, 128, "Biqi");
                        writeResponse(peer.getOutputStream(), 52, 0, "ability");
                        writeResponse(peer.getOutputStream(), 201, 0, "bag");
                        writeResponse(peer.getOutputStream(), Mir2LocalProtocolServer.SM_SEND_NOTICE, 0, "welcome");
                        byte[] noticeAck = readClientFrame(runIn);
                        assertEquals(Mir2LocalProtocolServer.CM_LOGIN_NOTICE_OK,
                                requestHeader(noticeAck)[1]);
                        byte[] logonBody = new byte[16];
                        java.nio.ByteBuffer.wrap(logonBody).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                                .putInt(0x01020300).putInt(0).putInt(1).putInt(0);
                        writeBinaryResponse(peer.getOutputStream(),
                                Mir2LocalProtocolServer.SM_LOGON, 1, 128, 128, 4, logonBody);
                        writeResponse(peer.getOutputStream(), 202, 0, "equipment");
                        writeResponse(peer.getOutputStream(),
                                Mir2LocalProtocolServer.SM_MAP_DESCRIPTION, 42, "Biqi");
                        byte[] move = readClientFrame(peer.getInputStream());
                        int[] walkHeader = requestHeader(move);
                        assertEquals(Mir2LocalProtocolServer.CM_WALK, walkHeader[1]);
                        assertEquals((128 * 65536) + 129, walkHeader[0]);
                        assertEquals(0, walkHeader[2]);
                        assertEquals(2, walkHeader[3]);
                        assertEquals(0, walkHeader[4]);
                        java.io.ByteArrayOutputStream walkResponses = new java.io.ByteArrayOutputStream();
                        writeResponse(walkResponses, Mir2ProtocolMessageIds.SM_MAP_DESCRIPTION, 42, "Biqi");

                        peer.getOutputStream().write(walkResponses.toByteArray());
                        peer.getOutputStream().flush();
                        byte[] run = readClientFrame(peer.getInputStream());
                        int[] runHeader = requestHeader(run);
                        assertEquals(Mir2LocalProtocolServer.CM_RUN, runHeader[1]);
                        assertEquals((128 * 65536) + 131, runHeader[0]);
                        assertEquals(0, runHeader[2]);
                        assertEquals(2, runHeader[3]);
                        assertEquals(0, runHeader[4]);
                        byte[] blocked = readClientFrame(peer.getInputStream());
                        int[] blockedHeader = requestHeader(blocked);
                        assertEquals(Mir2LocalProtocolServer.CM_WALK, blockedHeader[1]);
                        assertEquals((128 * 65536) + 132, blockedHeader[0]);
                        assertEquals(0, blockedHeader[2]);
                        assertEquals(2, blockedHeader[3]);
                        assertEquals(0, blockedHeader[4]);
                        writeBinaryResponse(peer.getOutputStream(), 28, 1, 131, 128, 2, new byte[8]);
                        byte[] pickup = readClientFrame(peer.getInputStream());
                        int[] pickupHeader = requestHeader(pickup);
                        assertEquals(Mir2LocalProtocolServer.CM_PICKUP, pickupHeader[1]);
                        assertEquals(0, pickupHeader[0]);
                        assertEquals(0, pickupHeader[2]);
                        assertEquals(0, pickupHeader[3]);
                        assertEquals(0, pickupHeader[4]);
                        writeResponse(peer.getOutputStream(), Mir2ProtocolMessageIds.SM_ITEM_HIDE, 7001, "");
                        byte[] npcClick = readClientFrame(peer.getInputStream());
                        int[] npcHeader = requestHeader(npcClick);
                        assertEquals(Mir2LocalProtocolServer.CM_CLICK_NPC, npcHeader[1]);
                        assertEquals(8200, npcHeader[0]);
                        assertEquals(0, npcHeader[2]);
                        assertEquals(0, npcHeader[3]);
                        assertEquals(0, npcHeader[4]);
                        writeResponse(peer.getOutputStream(), Mir2ProtocolMessageIds.SM_MERCHANT_SAY,
                                8200, "比奇商人/欢迎光临\\<购买/buy>");
                        byte[] choice = readClientFrame(peer.getInputStream());
                        int[] choiceHeader = requestHeader(choice);
                        assertEquals(Mir2LocalProtocolServer.CM_MERCHANT_DIALOG_SELECT, choiceHeader[1]);
                        assertEquals(8200, choiceHeader[0]);
                        assertEquals("buy", requestBody(choice));
                        writeResponse(peer.getOutputStream(),
                                Mir2ProtocolMessageIds.SM_MERCHANT_DIALOG_CLOSE, 8200, "");
                        byte[] spell = readClientFrame(peer.getInputStream());
                        int[] spellHeader = requestHeader(spell);
                        assertEquals(Mir2LocalProtocolServer.CM_SPELL, spellHeader[1]);
                        assertEquals(0, spellHeader[0]);
                        assertEquals(26, spellHeader[2]);
                        assertEquals(129, spellHeader[3]);
                        assertEquals(130, spellHeader[4]);
                        byte[] bagQuery = readClientFrame(peer.getInputStream());
                        int[] bagHeader = requestHeader(bagQuery);
                        assertEquals(Mir2LocalProtocolServer.CM_QUERY_BAG_ITEMS, bagHeader[1]);
                        assertEquals(0, bagHeader[0]);
                        assertEquals(0, bagHeader[2]);
                        assertEquals(0, bagHeader[3]);
                        assertEquals(0, bagHeader[4]);
                        java.nio.ByteBuffer bag = java.nio.ByteBuffer.allocate(12)
                                .order(java.nio.ByteOrder.LITTLE_ENDIAN);
                        bag.putShort((short) 1).putShort((short) 17).putShort((short) 100)
                                .putShort((short) 100).putInt(5001);
                        writeBinaryResponse(peer.getOutputStream(), Mir2ProtocolMessageIds.SM_BAG_ITEMS,
                                1, 0, 0, 0, bag.array());

                        byte[] sellPrice = readClientFrame(peer.getInputStream());
                        int[] sellPriceHeader = requestHeader(sellPrice);
                        assertEquals(Mir2ProtocolMessageIds.CM_MERCHANT_QUERY_SELL_PRICE, sellPriceHeader[1]);
                        assertEquals(5001, sellPriceHeader[0]);

                        byte[] sell = readClientFrame(peer.getInputStream());
                        int[] sellHeader = requestHeader(sell);
                        assertEquals(Mir2ProtocolMessageIds.CM_USER_SELL_ITEM, sellHeader[1]);
                        assertEquals(5001, sellHeader[0]);

                        byte[] repairCost = readClientFrame(peer.getInputStream());
                        int[] repairCostHeader = requestHeader(repairCost);
                        assertEquals(Mir2ProtocolMessageIds.CM_MERCHANT_QUERY_REPAIR_COST, repairCostHeader[1]);
                        assertEquals(5001, repairCostHeader[0]);

                        byte[] repair = readClientFrame(peer.getInputStream());
                        int[] repairHeader = requestHeader(repair);
                        assertEquals(Mir2ProtocolMessageIds.CM_USER_REPAIR_ITEM, repairHeader[1]);
                        assertEquals(5001, repairHeader[0]);

                        byte[] buy = readClientFrame(peer.getInputStream());
                        int[] buyHeader = requestHeader(buy);
                        assertEquals(Mir2ProtocolMessageIds.CM_USER_BUY_ITEM, buyHeader[1]);
                        assertEquals(8200, buyHeader[0]);
                        assertEquals(0x3344, buyHeader[2]);
                        assertEquals(0x1122, buyHeader[3]);
                        assertEquals("斩马刀", requestBody(buy));

                        byte[] detail = readClientFrame(peer.getInputStream());
                        int[] detailHeader = requestHeader(detail);
                        assertEquals(Mir2ProtocolMessageIds.CM_USER_GET_DETAIL_ITEM, detailHeader[1]);
                        assertEquals(8200, detailHeader[0]);
                        assertEquals(0, detailHeader[2]);
                        assertEquals("武器", requestBody(detail));
                        byte[] takeOn = readClientFrame(peer.getInputStream());
                        int[] takeOnHeader = requestHeader(takeOn);
                        assertEquals(Mir2LocalProtocolServer.CM_TAKE_ON_ITEM, takeOnHeader[1]);
                        assertEquals(5001, takeOnHeader[0]);
                        assertEquals(3, takeOnHeader[2]);
                        assertEquals(0, takeOnHeader[3]);
                        assertEquals(0, takeOnHeader[4]);
                        byte[] takeOff = readClientFrame(peer.getInputStream());
                        int[] takeOffHeader = requestHeader(takeOff);
                        assertEquals(Mir2LocalProtocolServer.CM_TAKE_OFF_ITEM, takeOffHeader[1]);
                        assertEquals(0, takeOffHeader[0]);
                        assertEquals(3, takeOffHeader[2]);
                        assertEquals(0, takeOffHeader[3]);
                        assertEquals(0, takeOffHeader[4]);
                        byte[] use = readClientFrame(peer.getInputStream());
                        int[] useHeader = requestHeader(use);
                        assertEquals(Mir2LocalProtocolServer.CM_EAT, useHeader[1]);
                        assertEquals(5001, useHeader[0]);
                        assertEquals(0, useHeader[2]);
                        assertEquals(0, useHeader[3]);
                        assertEquals(0, useHeader[4]);
                        byte[] drop = readClientFrame(peer.getInputStream());
                        int[] dropHeader = requestHeader(drop);
                        assertEquals(Mir2LocalProtocolServer.CM_DROP_ITEM, dropHeader[1]);
                        assertEquals(5001, dropHeader[0]);
                        assertEquals(1, dropHeader[2]);
                        assertEquals(0, dropHeader[3]);
                        assertEquals(0, dropHeader[4]);
                        byte[] goldDrop = readClientFrame(peer.getInputStream());
                        int[] goldHeader = requestHeader(goldDrop);
                        assertEquals(Mir2LocalProtocolServer.CM_DROP_GOLD, goldHeader[1]);
                        assertEquals(500, goldHeader[0]);
                        assertEquals(0, goldHeader[2]);
                        assertEquals(0, goldHeader[3]);
                        assertEquals(0, goldHeader[4]);
                        while (peer.getInputStream().read() != -1) { }
                    }
                } catch (Throwable failure) {
                    serverFailure.set(failure);
                }
            });
            server.start();
            Mir2TcpSessionBackend backend = new Mir2TcpSessionBackend(
                    "127.0.0.1", loginGate.getLocalPort(), 2000, 2000);
            try {
                backend.exchange(Mir2LocalProtocolServer.CM_PROTOCOL, 120040918, "");
                assertEquals(Mir2LocalProtocolServer.SM_PASS_OK_SELECT_SERVER,
                        backend.exchange(Mir2LocalProtocolServer.CM_ID_PASSWORD, "tester/secret").ident);
                assertEquals(Mir2LocalProtocolServer.SM_SELECT_SERVER_OK,
                        backend.exchange(Mir2LocalProtocolServer.CM_SELECT_SERVER, "ZoneA").ident);
                backend.reconnectAfterServerSelect();
                assertEquals(Mir2LocalProtocolServer.SM_QUERY_CHR,
                        backend.exchange(Mir2LocalProtocolServer.CM_QUERY_CHR, "tester/24680").ident);
                assertEquals(Mir2LocalProtocolServer.SM_START_PLAY,
                        backend.exchange(Mir2LocalProtocolServer.CM_SEL_CHR, "tester/Hero").ident);
                assertEquals(24680, backend.certification());
                assertEquals(Mir2LocalProtocolServer.SM_SEND_NOTICE,
                        backend.runLogin("**tester/Hero/24680/120040918/9").ident);
                Mir2SessionResponse[] start = backend.acknowledgeLoginNotice();
                assertTrue(start.length == 2 || start.length == 3);
                assertEquals(Mir2LocalProtocolServer.SM_NEW_MAP, start[0].ident);
                assertEquals("Biqi", start[0].body);
                assertEquals(Mir2LocalProtocolServer.SM_LOGON, start[1].ident);
                assertEquals(128, start[1].param);
                assertEquals(4, start[1].series);
                if (start.length == 3) {
                    assertEquals(Mir2LocalProtocolServer.SM_MAP_DESCRIPTION, start[2].ident);
                    assertEquals("Biqi", start[2].body);
                }
                assertEquals("SM_LOGON binary feature block must retain all 16 bytes",
                        16, start[1].body.length());
                java.util.List<Mir2SessionResponse> queuedEvents = backend.drainServerEvents();
                assertTrue(queuedEvents.size() >= 2);
                assertEquals(52, queuedEvents.get(0).ident);
                assertEquals(201, queuedEvents.get(1).ident);
                if (queuedEvents.size() > 2) assertEquals(202, queuedEvents.get(2).ident);
                java.nio.file.Path collisionPath = createCollisionMap();
                try (Mir2MapFile map = Mir2MapFile.open(collisionPath.toFile())) {
                    Mir2SessionResponse moved = backend.move(2, false, 129, 128, new Mir2MapCollision(map));
                    assertEquals(Mir2LocalProtocolServer.SM_WALK, moved.ident);
                    assertEquals(129, moved.param);
                    assertEquals(128, moved.tag);
                    assertEquals(2, moved.series);
                    java.util.List<Mir2SessionResponse> movementEvents = new java.util.ArrayList<>();
                    // The map-description event may arrive with the initial world-start batch
                    // or interleaved with the first one-way movement acknowledgement.
                    if (start.length == 3) movementEvents.add(start[2]);
                    long mapDescriptionDeadline = System.nanoTime()
                            + java.util.concurrent.TimeUnit.SECONDS.toNanos(3);
                    while (System.nanoTime() < mapDescriptionDeadline
                            && movementEvents.stream().noneMatch(event ->
                                    event.ident == Mir2LocalProtocolServer.SM_MAP_DESCRIPTION
                                            && event.recog == 42 && "Biqi".equals(event.body))) {
                        movementEvents.addAll(backend.pollServerEvents(100));
                    }
                    assertTrue("map description arriving after a one-way move must remain a world event",
                            movementEvents.stream().anyMatch(event ->
                                    event.ident == Mir2LocalProtocolServer.SM_MAP_DESCRIPTION
                                            && event.recog == 42 && "Biqi".equals(event.body)));
                    Mir2SessionResponse ran = backend.move(2, true, 131, 128, new Mir2MapCollision(map));
                    assertEquals(Mir2LocalProtocolServer.SM_RUN, ran.ident);
                    assertEquals(131, ran.param);
                    assertEquals(128, ran.tag);
                    assertEquals(2, ran.series);
                    Mir2SessionResponse blocked = backend.move(2, false, 132, 128, new Mir2MapCollision(map));
                    assertEquals(11, blocked.ident);
                    backend.pickup();
                    java.util.List<Mir2SessionResponse> later = new java.util.ArrayList<>();
                    long moveFailDeadline = System.nanoTime()
                            + java.util.concurrent.TimeUnit.SECONDS.toNanos(3);
                    while (System.nanoTime() < moveFailDeadline
                            && later.stream().noneMatch(event ->
                                    event.ident == 28 && event.param == 131
                                            && event.tag == 128 && event.series == 2)) {
                        later.addAll(backend.pollServerEvents(100));
                    }
                    if (serverFailure.get() != null) {
                        throw new AssertionError("RunGate test fixture failed before sending SM_MOVEFAIL",
                                serverFailure.get());
                    }
                    assertTrue("expected authoritative SM_MOVEFAIL after draining preceding world events; received="
                                    + later.stream().map(event -> event.ident + ":"
                                            + event.recog + "," + event.param + "," + event.tag + "," + event.series)
                                            .collect(java.util.stream.Collectors.joining(";")),
                            later.stream().anyMatch(event ->
                                    event.ident == 28 && event.param == 131
                                            && event.tag == 128 && event.series == 2));
                    java.util.List<Mir2SessionResponse> itemEvents = new java.util.ArrayList<>(later);
                    long itemHideDeadline = System.nanoTime()
                            + java.util.concurrent.TimeUnit.SECONDS.toNanos(3);
                    while (System.nanoTime() < itemHideDeadline
                            && itemEvents.stream().noneMatch(event ->
                                    event.ident == Mir2ProtocolMessageIds.SM_ITEM_HIDE
                                            && event.recog == 7001)) {
                        itemEvents.addAll(backend.pollServerEvents(100));
                    }
                    assertTrue("CM_PICKUP should be followed by authoritative SM_ITEM_HIDE",
                            itemEvents.stream().anyMatch(event ->
                                    event.ident == Mir2ProtocolMessageIds.SM_ITEM_HIDE
                                            && event.recog == 7001));
                    backend.clickNpc(8200);
                    java.util.List<Mir2SessionResponse> npcEvents = new java.util.ArrayList<>();
                    long npcDeadline = System.nanoTime()
                            + java.util.concurrent.TimeUnit.SECONDS.toNanos(3);
                    while (System.nanoTime() < npcDeadline
                            && npcEvents.stream().noneMatch(event ->
                                    event.ident == Mir2ProtocolMessageIds.SM_MERCHANT_SAY
                                            && event.recog == 8200)) {
                        npcEvents.addAll(backend.pollServerEvents(100));
                    }
                    assertTrue("CM_CLICKNPC should receive the server merchant dialogue",
                            npcEvents.stream().anyMatch(event ->
                                    event.ident == Mir2ProtocolMessageIds.SM_MERCHANT_SAY
                                            && event.recog == 8200
                                            && "比奇商人/欢迎光临\\<购买/buy>".equals(event.body)));
                    backend.selectMerchantDialog(8200, "buy");
                    // The fixture has already emitted SM_MERCHANT_DIALOG_CLOSE and is
                    // waiting for the next one-way action. Send that action before
                    // closing the test session; this verifies the choice frame without
                    // relying on a timing-sensitive extra socket poll.
                    backend.castSpell(26, 129, 130);
                    backend.queryBagItems();
                    java.util.List<Mir2SessionResponse> bagEvents = new java.util.ArrayList<>();
                    long bagDeadline = System.nanoTime()
                            + java.util.concurrent.TimeUnit.SECONDS.toNanos(3);
                    while (System.nanoTime() < bagDeadline
                            && bagEvents.stream().noneMatch(event ->
                                    event.ident == Mir2ProtocolMessageIds.SM_BAG_ITEMS)) {
                        bagEvents.addAll(backend.pollServerEvents(100));
                    }
                    Mir2SessionResponse bagEvent = bagEvents.stream()
                            .filter(event -> event.ident == Mir2ProtocolMessageIds.SM_BAG_ITEMS)
                            .findFirst().orElse(null);
                    assertTrue("CM_QUERY_BAG_ITEMS should receive an authoritative bag snapshot",
                            bagEvent != null);
                    java.util.List<Mir2BagItemsDecoder.Item> bagItems =
                            Mir2BagItemsDecoder.decode(bagEvent);
                    assertEquals(1, bagItems.size());
                    assertEquals(17, bagItems.get(0).itemIndex);
                    assertEquals(5001, bagItems.get(0).makeIndex);
                    backend.queryMerchantSellPrice(5001);
                    backend.sellMerchantItem(5001);
                    backend.queryMerchantRepairCost(5001);
                    backend.repairMerchantItem(5001);
                    backend.buyMerchantItem(8200, 0x11223344, "斩马刀");
                    backend.getMerchantDetailItems(8200, 0, "武器");
                    backend.takeOnItem(5001, 3);
                    backend.takeOffItem(3);
                    backend.useItem(5001);
                    backend.dropItem(5001, 1);
                    backend.dropGold(500);
                } finally {
                    java.nio.file.Files.deleteIfExists(collisionPath);
                }
            } catch (IOException transportFailure) {
                if (serverFailure.get() != null) {
                    throw new AssertionError("RunGate fixture failed before the client transport closed",
                            serverFailure.get());
                }
                throw transportFailure;
            } finally {
                backend.close();
                server.join(4000);
            }
            assertTrue("TCP gate test server must finish", !server.isAlive());
            if (serverFailure.get() != null) throw new AssertionError(serverFailure.get());
        }
    }

    @Test public void pollsUnsolicitedRunGateEventsAndTreatsIdleTimeoutAsNormal() throws Exception {
        try (ServerSocket listener = new ServerSocket(0)) {
            AtomicReference<Throwable> serverFailure = new AtomicReference<>();
            Thread server = new Thread(() -> {
                try (Socket peer = listener.accept()) {
                    readClientFrame(peer.getInputStream()); // CM_PROTOCOL
                    writeResponse(peer.getOutputStream(), 203, 7, "world-object");
                    Thread.sleep(500);
                } catch (Throwable failure) {
                    serverFailure.set(failure);
                }
            });
            server.start();
            Mir2TcpSessionBackend backend = new Mir2TcpSessionBackend(
                    "127.0.0.1", listener.getLocalPort(), 2000, 1500);
            try {
                backend.exchange(Mir2LocalProtocolServer.CM_PROTOCOL, 120040918, "");
                java.util.List<Mir2SessionResponse> events = backend.pollServerEvents(300);
                assertEquals(1, events.size());
                assertEquals(203, events.get(0).ident);
                assertEquals(7, events.get(0).recog);
                assertEquals("world-object", events.get(0).body);

                long start = System.nanoTime();
                assertTrue(backend.pollServerEvents(100).isEmpty());
                long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
                assertTrue("idle poll should wait for its timeout", elapsedMs >= 50);
                assertTrue(backend.pollServerEvents(100).isEmpty());
            } finally {
                backend.close();
                server.join(2000);
            }
            if (serverFailure.get() != null) throw new AssertionError(serverFailure.get());
        }
    }

    private static int[] requestHeader(byte[] frame) {
        return Mir2ProtocolCodec.decodeMessage(java.util.Arrays.copyOfRange(
                Mir2ProtocolCodec.framePayload(frame, true), 0, 16));
    }

    private static String requestBody(byte[] frame) {
        byte[] payload = Mir2ProtocolCodec.framePayload(frame, true);
        return Mir2ProtocolCodec.decodeString(java.util.Arrays.copyOfRange(payload, 16, payload.length));
    }

    private static java.nio.file.Path createCollisionMap() throws Exception {
        java.nio.file.Path file = java.nio.file.Files.createTempFile("mir2-tcp-collision", ".map");
        java.nio.ByteBuffer bytes = java.nio.ByteBuffer.allocate(64)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN);
        bytes.putShort((short) 1).putShort((short) 1);
        bytes.position(52);
        bytes.putShort((short) 0).putShort((short) 0).putShort((short) 0);
        bytes.put((byte) 0).put((byte) 0).put((byte) 0).put((byte) 0)
                .put((byte) 0).put((byte) 0);
        java.nio.file.Files.write(file, bytes.array());
        return file;
    }

    private static void writeResponseWithPosition(OutputStream out, int ident, int recog,
                                                   int param, int tag, int series)
            throws Exception {
        byte[] header = Mir2ProtocolCodec.encodeMessage(ident, recog, param, tag, series);
        out.write(Mir2ProtocolCodec.serverFrame(header));
        out.flush();
    }

    private static void writeBinaryResponse(OutputStream out, int ident, int recog,
                                              int param, int tag, int series, byte[] body)
            throws Exception {
        byte[] header = Mir2ProtocolCodec.encodeMessage(ident, recog, param, tag, series);
        byte[] encodedBody = Mir2ProtocolCodec.encode6Bit(body);
        byte[] payload = new byte[header.length + encodedBody.length];
        System.arraycopy(header, 0, payload, 0, header.length);
        System.arraycopy(encodedBody, 0, payload, header.length, encodedBody.length);
        out.write(Mir2ProtocolCodec.serverFrame(payload));
        out.flush();
    }

    private static void writeResponse(OutputStream out, int ident, int recog, String body)
            throws Exception {
        byte[] header = Mir2ProtocolCodec.encodeMessage(ident, recog, 0, 0, 0);
        byte[] encodedBody = body == null || body.isEmpty()
                ? new byte[0] : Mir2ProtocolCodec.encodeString(body);
        byte[] payload = new byte[header.length + encodedBody.length];
        System.arraycopy(header, 0, payload, 0, header.length);
        System.arraycopy(encodedBody, 0, payload, header.length, encodedBody.length);
        out.write(Mir2ProtocolCodec.serverFrame(payload));
        out.flush();
    }

    private static byte[] readClientFrame(InputStream in) throws Exception {
        ByteArrayOutputStream frame = new ByteArrayOutputStream();
        int value;
        while ((value = in.read()) != -1) {
            frame.write(value);
            if (value == '!') return frame.toByteArray();
        }
        throw new java.io.IOException("client closed before completing MIR2 frame");
    }
}
