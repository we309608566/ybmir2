package com.mir2.android.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;

public class Mir2TcpProtocolTransportTest {
    @Test public void loopbackGateSendsRequestAndReceivesFragmentedResponse() throws Exception {
        try (ServerSocket listener = new ServerSocket(0)) {
            AtomicReference<Throwable> serverFailure = new AtomicReference<>();
            Thread server = new Thread(() -> {
                try (Socket peer = listener.accept()) {
                    InputStream in = peer.getInputStream();
                    ByteArrayOutputStream request = new ByteArrayOutputStream();
                    int value;
                    while ((value = in.read()) != -1) {
                        request.write(value);
                        if (value == '!') break;
                    }
                    byte[] received = request.toByteArray();
                    assertTrue(received.length >= 19);
                    assertEquals('#', received[0]);
                    assertEquals('1', received[1]);

                    byte[] header = Mir2ProtocolCodec.encodeMessage(3001, 0x12345678, 0, 0, 0);
                    byte[] body = Mir2ProtocolCodec.encodeString("OK");
                    byte[] payload = new byte[header.length + body.length];
                    System.arraycopy(header, 0, payload, 0, header.length);
                    System.arraycopy(body, 0, payload, header.length, body.length);
                    byte[] response = Mir2ProtocolCodec.serverFrame(payload);
                    OutputStream out = peer.getOutputStream();
                    out.write(response, 0, 4);
                    out.flush();
                    out.write(response, 4, response.length - 4);
                    out.flush();
                } catch (Throwable failure) {
                    serverFailure.set(failure);
                }
            });
            server.start();

            Mir2TcpProtocolTransport transport = new Mir2TcpProtocolTransport();
            try {
                transport.connect("127.0.0.1", listener.getLocalPort(), 2000, 2000);
                assertTrue(transport.isConnected());
                transport.sendRequest(2001, 0x12345678, 0, 0, 0, new byte[0]);
                List<Mir2ProtocolPacket> packets = transport.readPackets();
                long deadline = System.currentTimeMillis() + 2000;
                while (packets.isEmpty() && System.currentTimeMillis() < deadline) {
                    packets = transport.readPackets();
                }
                assertEquals(1, packets.size());
                assertEquals(3001, packets.get(0).ident);
                assertEquals("OK", packets.get(0).bodyUtf8());
            } finally {
                transport.close();
                server.join(2000);
            }
            if (serverFailure.get() != null) throw new AssertionError(serverFailure.get());
            assertFalse(transport.isConnected());
        }
    }
    @Test public void sendsHeaderlessRunLoginFrameWithoutAddingMessageHeader() throws Exception {
        try (ServerSocket listener = new ServerSocket(0)) {
            AtomicReference<Throwable> serverFailure = new AtomicReference<>();
            Thread server = new Thread(() -> {
                try (Socket peer = listener.accept()) {
                    InputStream in = peer.getInputStream();
                    ByteArrayOutputStream request = new ByteArrayOutputStream();
                    int value;
                    while ((value = in.read()) != -1) {
                        request.write(value);
                        if (value == '!') break;
                    }
                    byte[] frame = request.toByteArray();
                    assertEquals('#', frame[0]);
                    assertEquals('1', frame[1]);
                    assertEquals("**111111/Hero/1357911/120040918/9",
                            Mir2ProtocolCodec.decodeString(
                                    Mir2ProtocolCodec.framePayload(frame, true)));
                    byte[] header = Mir2ProtocolCodec.encodeMessage(658, 0, 0, 0, 0);
                    byte[] body = Mir2ProtocolCodec.encodeString("NOTICE");
                    byte[] payload = new byte[header.length + body.length];
                    System.arraycopy(header, 0, payload, 0, header.length);
                    System.arraycopy(body, 0, payload, header.length, body.length);
                    OutputStream out = peer.getOutputStream();
                    out.write(Mir2ProtocolCodec.serverFrame(payload));
                    out.flush();
                } catch (Throwable failure) {
                    serverFailure.set(failure);
                }
            });
            server.start();
            Mir2TcpProtocolTransport transport = new Mir2TcpProtocolTransport();
            try {
                transport.connect("127.0.0.1", listener.getLocalPort(), 2000, 1000);
                List<Mir2ProtocolPacket> reply = transport.exchangeRawRequest(
                        Mir2ProtocolCodec.encodeString("**111111/Hero/1357911/120040918/9"), 1000);
                assertEquals(1, reply.size());
                assertEquals(658, reply.get(0).ident);
                assertEquals("NOTICE", reply.get(0).bodyUtf8());
            } finally {
                transport.close();
                server.join(2000);
            }
            if (serverFailure.get() != null) throw new AssertionError(serverFailure.get());
        }
    }

    @Test public void exchangeRequestWaitsForCompleteReplyAndRestoresSocketTimeout() throws Exception {
        try (ServerSocket listener = new ServerSocket(0)) {
            AtomicReference<Throwable> serverFailure = new AtomicReference<>();
            Thread server = new Thread(() -> {
                try (Socket peer = listener.accept()) {
                    InputStream in = peer.getInputStream();
                    while (in.read() != '!') { }
                    byte[] header = Mir2ProtocolCodec.encodeMessage(3002, 0x12345678, 0, 0, 0);
                    byte[] body = Mir2ProtocolCodec.encodeString("EXCHANGE_OK");
                    byte[] payload = new byte[header.length + body.length];
                    System.arraycopy(header, 0, payload, 0, header.length);
                    System.arraycopy(body, 0, payload, header.length, body.length);
                    OutputStream out = peer.getOutputStream();
                    out.write(Mir2ProtocolCodec.serverFrame(payload));
                    out.flush();
                } catch (Throwable failure) {
                    serverFailure.set(failure);
                }
            });
            server.start();
            Mir2TcpProtocolTransport transport = new Mir2TcpProtocolTransport();
            try {
                transport.connect("127.0.0.1", listener.getLocalPort(), 2000, 1500);
                List<Mir2ProtocolPacket> reply = transport.exchangeRequest(
                        2002, 0x12345678, 0, 0, 0, new byte[0], 1000);
                assertEquals(1, reply.size());
                assertEquals(3002, reply.get(0).ident);
                assertEquals("EXCHANGE_OK", reply.get(0).bodyUtf8());
                assertEquals(1500, transport.getReadTimeoutMs());
            } finally {
                transport.close();
                server.join(2000);
            }
            if (serverFailure.get() != null) throw new AssertionError(serverFailure.get());
        }
    }

    @Test public void eventPollTimeoutCannotStealRequestAckOrChangeItsDeadline() throws Exception {
        try (ServerSocket listener = new ServerSocket(0)) {
            AtomicReference<Throwable> serverFailure = new AtomicReference<>();
            CountDownLatch requestReceived = new CountDownLatch(1);
            Thread server = new Thread(() -> {
                try (Socket peer = listener.accept()) {
                    readUntilTerminator(peer.getInputStream());
                    requestReceived.countDown();
                    Thread.sleep(120L);
                    OutputStream out = peer.getOutputStream();
                    out.write(Mir2ProtocolCodec.serverFrame(
                            Mir2ProtocolCodec.encodeMessage(3005, 0x12345678, 0, 0, 0)));
                    out.flush();
                    // Keep the stream open so the queued poll observes its own timeout,
                    // not EOF from the short-lived test server.
                    Thread.sleep(250L);
                } catch (Throwable failure) {
                    serverFailure.set(failure);
                }
            });
            server.start();
            Mir2TcpProtocolTransport transport = new Mir2TcpProtocolTransport();
            AtomicReference<List<Mir2ProtocolPacket>> reply = new AtomicReference<>();
            AtomicReference<Throwable> requestFailure = new AtomicReference<>();
            AtomicReference<List<Mir2ProtocolPacket>> pollPackets = new AtomicReference<>();
            AtomicReference<Throwable> pollFailure = new AtomicReference<>();
            try {
                transport.connect("127.0.0.1", listener.getLocalPort(), 2000, 1000);
                Thread request = new Thread(() -> {
                    try {
                        reply.set(transport.exchangeRequest(
                                2005, 0x12345678, 0, 0, 0, new byte[0], 800));
                    } catch (Throwable failure) {
                        requestFailure.set(failure);
                    }
                });
                request.start();
                assertTrue("server should receive request", requestReceived.await(2, TimeUnit.SECONDS));
                Thread poll = new Thread(() -> {
                    try {
                        pollPackets.set(transport.readPackets(40));
                    } catch (Throwable failure) {
                        pollFailure.set(failure);
                    }
                });
                poll.start();
                request.join(2000);
                poll.join(2000);
                assertFalse("request worker should finish", request.isAlive());
                assertFalse("poll worker should finish", poll.isAlive());
                assertEquals(null, requestFailure.get());
                assertEquals(1, reply.get().size());
                assertEquals(3005, reply.get().get(0).ident);
                assertTrue("idle poll should time out after the request releases the stream",
                        pollFailure.get() instanceof java.net.SocketTimeoutException);
                assertEquals(null, pollPackets.get());
                assertEquals(1000, transport.getReadTimeoutMs());
                assertTrue(transport.isConnected());
            } finally {
                transport.close();
                server.join(2000);
            }
            if (serverFailure.get() != null) throw new AssertionError(serverFailure.get());
        }
    }

    @Test public void exchangeRequestWaitsForSplitMultiPacketStartSequence() throws Exception {
        try (ServerSocket listener = new ServerSocket(0)) {
            AtomicReference<Throwable> serverFailure = new AtomicReference<>();
            Thread server = new Thread(() -> {
                try (Socket peer = listener.accept()) {
                    InputStream in = peer.getInputStream();
                    while (in.read() != '!') { }
                    OutputStream out = peer.getOutputStream();
                    out.write(Mir2ProtocolCodec.serverFrame(
                            Mir2ProtocolCodec.encodeMessage(Mir2LocalProtocolServer.SM_NEW_MAP, 10, 20, 0, 0)));
                    out.flush();
                    Thread.sleep(80L);
                    out.write(Mir2ProtocolCodec.serverFrame(
                            Mir2ProtocolCodec.encodeMessage(Mir2LocalProtocolServer.SM_LOGON, 1, 10, 20, 4)));
                    out.flush();
                } catch (Throwable failure) {
                    serverFailure.set(failure);
                }
            });
            server.start();
            Mir2TcpProtocolTransport transport = new Mir2TcpProtocolTransport();
            try {
                transport.connect("127.0.0.1", listener.getLocalPort(), 2000, 1200);
                List<Mir2ProtocolPacket> packets = transport.exchangeRequest(
                        Mir2LocalProtocolServer.CM_LOGIN_NOTICE_OK, 0, 0, 0, 0,
                        new byte[0], 1000, 2);
                assertEquals(2, packets.size());
                assertEquals(Mir2LocalProtocolServer.SM_NEW_MAP, packets.get(0).ident);
                assertEquals(Mir2LocalProtocolServer.SM_LOGON, packets.get(1).ident);
            } finally {
                transport.close();
                server.join(2000);
            }
            if (serverFailure.get() != null) throw new AssertionError(serverFailure.get());
        }
    }

    @Test public void exchangeTimeoutRetiresStreamBeforeRetry() throws Exception {
        try (ServerSocket listener = new ServerSocket(0)) {
            AtomicReference<Throwable> serverFailure = new AtomicReference<>();
            Thread server = new Thread(() -> {
                try {
                    try (Socket first = listener.accept()) {
                        readUntilTerminator(first.getInputStream());
                        Thread.sleep(250);
                    }
                    try (Socket second = listener.accept()) {
                        readUntilTerminator(second.getInputStream());
                        byte[] header = Mir2ProtocolCodec.encodeMessage(3003, 0x12345678, 0, 0, 0);
                        OutputStream out = second.getOutputStream();
                        out.write(Mir2ProtocolCodec.serverFrame(header));
                        out.flush();
                    }
                } catch (Throwable failure) {
                    serverFailure.set(failure);
                }
            });
            server.start();
            Mir2TcpProtocolTransport transport = new Mir2TcpProtocolTransport();
            try {
                transport.connect("127.0.0.1", listener.getLocalPort(), 2000, 1200);
                boolean timedOut = false;
                try {
                    transport.exchangeRequest(2003, 0x12345678, 0, 0, 0,
                            new byte[0], 100);
                } catch (java.net.SocketTimeoutException expected) {
                    timedOut = true;
                }
                assertTrue("request exchange should time out", timedOut);
                assertTrue("ambiguous timed-out stream must be retired", !transport.isConnected());
                assertEquals(1200, transport.getReadTimeoutMs());
                transport.connect("127.0.0.1", listener.getLocalPort(), 2000, 1200);
                List<Mir2ProtocolPacket> reply = transport.exchangeRequest(
                        2004, 0x12345678, 0, 0, 0, new byte[0], 1000);
                assertEquals(1, reply.size());
                assertEquals(3003, reply.get(0).ident);
            } finally {
                transport.close();
                server.join(2000);
            }
            if (serverFailure.get() != null) throw new AssertionError(serverFailure.get());
        }
    }


    @Test public void rawExchangeTimeoutAlsoRetiresStreamBeforeRetry() throws Exception {
        try (ServerSocket listener = new ServerSocket(0)) {
            AtomicReference<Throwable> serverFailure = new AtomicReference<>();
            Thread server = new Thread(() -> {
                try {
                    try (Socket first = listener.accept()) {
                        readUntilTerminator(first.getInputStream());
                        Thread.sleep(250L);
                    }
                    try (Socket second = listener.accept()) {
                        readUntilTerminator(second.getInputStream());
                        byte[] header = Mir2ProtocolCodec.encodeMessage(3004, 0, 0, 0, 0);
                        OutputStream out = second.getOutputStream();
                        out.write(Mir2ProtocolCodec.serverFrame(header));
                        out.flush();
                    }
                } catch (Throwable failure) {
                    serverFailure.set(failure);
                }
            });
            server.start();
            Mir2TcpProtocolTransport transport = new Mir2TcpProtocolTransport();
            try {
                transport.connect("127.0.0.1", listener.getLocalPort(), 2000, 1200);
                boolean timedOut = false;
                try {
                    transport.exchangeRawRequest(Mir2ProtocolCodec.encodeString("**raw-timeout"), 100);
                } catch (java.net.SocketTimeoutException expected) {
                    timedOut = true;
                }
                assertTrue("raw exchange should time out", timedOut);
                assertTrue("ambiguous raw stream must be retired", !transport.isConnected());
                transport.connect("127.0.0.1", listener.getLocalPort(), 2000, 1200);
                List<Mir2ProtocolPacket> reply = transport.exchangeRawRequest(
                        Mir2ProtocolCodec.encodeString("**raw-retry"), 1000);
                assertEquals(1, reply.size());
                assertEquals(3004, reply.get(0).ident);
            } finally {
                transport.close();
                server.join(2000);
            }
            if (serverFailure.get() != null) throw new AssertionError(serverFailure.get());
        }
    }

    @Test public void exchangeRejectsUnboundedMinimumPacketCount() throws Exception {
        Mir2TcpProtocolTransport transport = new Mir2TcpProtocolTransport();
        boolean rejected = false;
        try {
            transport.exchangeRequest(2001, 0, 0, 0, 0, new byte[0], 1000,
                    Mir2TcpProtocolTransport.MAX_EXCHANGE_PACKETS + 1);
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }
        assertTrue("exchange packet count must be bounded", rejected);
        assertFalse(transport.isConnected());
    }

    @Test public void closeUnblocksAThreadWaitingForGateData() throws Exception {
        try (ServerSocket listener = new ServerSocket(0)) {
            Thread server = new Thread(() -> {
                try (Socket peer = listener.accept()) {
                    Thread.sleep(3000L);
                } catch (Exception ignored) { }
            });
            server.start();
            Mir2TcpProtocolTransport transport = new Mir2TcpProtocolTransport();
            transport.connect("127.0.0.1", listener.getLocalPort(), 2000, 0);
            AtomicReference<Throwable> readFailure = new AtomicReference<>();
            Thread reader = new Thread(() -> {
                try {
                    transport.readPackets();
                    readFailure.set(new AssertionError("read should be interrupted by close"));
                } catch (java.io.IOException expected) {
                    readFailure.set(expected);
                }
            });
            reader.start();
            Thread.sleep(100L);
            transport.close();
            reader.join(1500L);
            server.join(1500L);
            assertFalse("blocking read thread must stop after close", reader.isAlive());
            assertTrue("read should report socket closure", readFailure.get() instanceof java.io.IOException);
        }
    }

    @Test public void readTimeoutDoesNotDiscardHealthyConnection() throws Exception {
        try (ServerSocket listener = new ServerSocket(0)) {
            Thread server = new Thread(() -> {
                try (Socket peer = listener.accept()) {
                    Thread.sleep(500L);
                } catch (Exception ignored) { }
            });
            server.start();
            Mir2TcpProtocolTransport transport = new Mir2TcpProtocolTransport();
            try {
                transport.connect("127.0.0.1", listener.getLocalPort(), 2000, 120);
                boolean timedOut = false;
                try {
                    transport.readPackets();
                } catch (java.net.SocketTimeoutException expected) {
                    timedOut = true;
                }
                assertTrue("read should honor configured timeout", timedOut);
                assertTrue("a read timeout must leave the socket available for retry", transport.isConnected());
            } finally {
                transport.close();
                server.join(1500L);
            }
        }
    }

    private static byte[] readUntilTerminator(InputStream input) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int value;
        while ((value = input.read()) != -1) {
            bytes.write(value);
            if (value == '!') return bytes.toByteArray();
        }
        throw new java.io.IOException("client closed before request terminator");
    }

}
