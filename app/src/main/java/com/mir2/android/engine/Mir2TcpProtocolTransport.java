package com.mir2.android.engine;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Collections;
import java.util.List;

/**
 * Blocking TCP gate transport. Call from a worker thread, never the Android UI thread.
 * A timeout while waiting for a response is surfaced to the caller; reconnect is explicit.
 */
public final class Mir2TcpProtocolTransport implements AutoCloseable {
    /** Upper bound for one request/response exchange, including interleaved world events. */
    static final int MAX_EXCHANGE_PACKETS = 512;
    private final Mir2ProtocolConnection protocol = new Mir2ProtocolConnection();
    private final Object exchangeLock = new Object();
    private Socket socket;
    private InputStream input;
    private OutputStream output;
    private int readTimeoutMs;

    public synchronized boolean isConnected() {
        return socket != null && socket.isConnected() && !socket.isClosed()
                && !socket.isInputShutdown() && !socket.isOutputShutdown();
    }

    public void connect(String host, int port, int connectTimeoutMs,
                        int readTimeoutMs) throws IOException {
        if (host == null || host.trim().isEmpty()) throw new IllegalArgumentException("host is empty");
        if (port < 1 || port > 65535) throw new IllegalArgumentException("invalid port");
        if (connectTimeoutMs < 1 || readTimeoutMs < 0) throw new IllegalArgumentException("invalid timeout");
        synchronized (exchangeLock) {
            synchronized (this) {
                close();
                Socket candidate = new Socket();
                try {
                    candidate.setTcpNoDelay(true);
                    candidate.connect(new InetSocketAddress(host.trim(), port), connectTimeoutMs);
                    candidate.setSoTimeout(readTimeoutMs);
                    socket = candidate;
                    input = candidate.getInputStream();
                    output = candidate.getOutputStream();
                    this.readTimeoutMs = readTimeoutMs;
                    protocol.reset();
                } catch (IOException | RuntimeException failure) {
                    try { candidate.close(); } catch (IOException ignored) { }
                    socket = null;
                    input = null;
                    output = null;
                    throw failure;
                }
            }
        }
    }

    public void sendRequest(int ident, int recog, int param, int tag,
                            int series, byte[] encodedBody) throws IOException {
        synchronized (exchangeLock) {
            synchronized (this) {
                ensureConnected();
                byte[] frame = protocol.encodeRequest(ident, recog, param, tag, series, encodedBody);
                try {
                    output.write(frame);
                    output.flush();
                } catch (IOException failure) {
                    closeAfterFailure();
                    throw failure;
                }
            }
        }
    }

    /** Sends an original headerless RunLogin payload on the active gate connection. */
    public void sendRawRequest(byte[] encodedPayload) throws IOException {
        synchronized (exchangeLock) {
            synchronized (this) {
                ensureConnected();
                byte[] frame = protocol.encodeRawRequest(encodedPayload);
                try {
                    output.write(frame);
                    output.flush();
                } catch (IOException failure) {
                    closeAfterFailure();
                    throw failure;
                }
            }
        }
    }

    /** Sends a headerless request and waits for the next complete server packet(s). */
    public List<Mir2ProtocolPacket> exchangeRawRequest(byte[] encodedPayload,
                                                        int responseTimeoutMs) throws IOException {
        if (responseTimeoutMs < 1) {
            throw new IllegalArgumentException("response timeout must be positive");
        }
        synchronized (exchangeLock) {
            final Socket active;
            final int previousTimeout;
            synchronized (this) {
                ensureConnected();
                active = socket;
                previousTimeout = active.getSoTimeout();
            }
            long deadline = System.nanoTime() + responseTimeoutMs * 1_000_000L;
            try {
                sendRawRequest(encodedPayload);
                while (true) {
                    long remainingNanos = deadline - System.nanoTime();
                    if (remainingNanos <= 0) {
                        throw new SocketTimeoutException("timed out waiting for MIR2 raw response");
                    }
                    long remainingMs = Math.max(1L,
                            (remainingNanos + 999_999L) / 1_000_000L);
                    synchronized (this) {
                        if (socket != active || !isConnected()) {
                            throw new IOException("MIR2 gate connection was closed during raw exchange");
                        }
                        active.setSoTimeout((int) Math.min(Integer.MAX_VALUE, remainingMs));
                    }
                    List<Mir2ProtocolPacket> packets = readPackets();
                    if (!packets.isEmpty()) return packets;
                }
            } catch (IOException failure) {
                synchronized (this) {
                    if (socket == active) closeAfterFailure();
                }
                throw failure;
            } finally {
                synchronized (this) {
                    if (socket == active && isConnected()) active.setSoTimeout(previousTimeout);
                }
            }
        }
    }

    /** Sends a headerless request and collects packets through a specific terminal message. */
    public List<Mir2ProtocolPacket> exchangeRawRequestUntil(byte[] encodedPayload,
                                                             int responseTimeoutMs,
                                                             int terminalIdent) throws IOException {
        if (responseTimeoutMs < 1 || terminalIdent < 0) {
            throw new IllegalArgumentException("response timeout and terminal message are required");
        }
        synchronized (exchangeLock) {
            sendRawRequest(encodedPayload);
            return readUntilIdent(responseTimeoutMs, terminalIdent, "raw MIR2 response");
        }
    }

    /** Sends a normal CM request and collects interleaved SM packets through a terminal message. */
    public List<Mir2ProtocolPacket> exchangeRequestUntil(int ident, int recog, int param, int tag,
                                                          int series, byte[] encodedBody,
                                                          int responseTimeoutMs, int terminalIdent)
            throws IOException {
        if (responseTimeoutMs < 1 || terminalIdent < 0) {
            throw new IllegalArgumentException("response timeout and terminal message are required");
        }
        synchronized (exchangeLock) {
            sendRequest(ident, recog, param, tag, series, encodedBody);
            return readUntilIdent(responseTimeoutMs, terminalIdent, "MIR2 gate response");
        }
    }

    /** Sends one request and waits through interleaved events for any accepted response ID. */
    public List<Mir2ProtocolPacket> exchangeRequestUntilAny(int ident, int recog, int param, int tag,
                                                             int series, byte[] encodedBody,
                                                             int responseTimeoutMs, int... terminalIdents)
            throws IOException {
        if (responseTimeoutMs < 1 || terminalIdents == null || terminalIdents.length == 0) {
            throw new IllegalArgumentException("response timeout and terminal message IDs are required");
        }
        for (int terminalIdent : terminalIdents) {
            if (terminalIdent < 0 || terminalIdent > 0xffff) {
                throw new IllegalArgumentException("terminal message ID is outside uint16 range");
            }
        }
        synchronized (exchangeLock) {
            sendRequest(ident, recog, param, tag, series, encodedBody);
            return readUntilAny(responseTimeoutMs, terminalIdents, "MIR2 gate response");
        }
    }

    private List<Mir2ProtocolPacket> readUntilIdent(int responseTimeoutMs, int terminalIdent,
                                                     String operation) throws IOException {
        return readUntilAny(responseTimeoutMs, new int[]{terminalIdent}, operation);
    }

    private List<Mir2ProtocolPacket> readUntilAny(int responseTimeoutMs, int[] terminalIdents,
                                                  String operation) throws IOException {
        if (terminalIdents == null || terminalIdents.length == 0) {
            throw new IllegalArgumentException("at least one terminal message identifier is required");
        }
        final Socket active;
        final int previousTimeout;
        synchronized (this) {
            ensureConnected();
            active = socket;
            previousTimeout = active.getSoTimeout();
        }
        long deadline = System.nanoTime() + responseTimeoutMs * 1_000_000L;
        List<Mir2ProtocolPacket> collected = new java.util.ArrayList<>();
        try {
            while (true) {
                long remainingNanos = deadline - System.nanoTime();
                if (remainingNanos <= 0) {
                    throw new SocketTimeoutException("timed out waiting for " + operation
                            + " terminal SM IDs " + java.util.Arrays.toString(terminalIdents));
                }
                long remainingMs = Math.max(1L,
                        (remainingNanos + 999_999L) / 1_000_000L);
                synchronized (this) {
                    if (socket != active || !isConnected()) {
                        throw new IOException("MIR2 gate connection was closed during " + operation);
                    }
                    active.setSoTimeout((int) Math.min(Integer.MAX_VALUE, remainingMs));
                }
                List<Mir2ProtocolPacket> chunk = readPackets();
                if (chunk.isEmpty()) continue;
                appendExchangePackets(collected, chunk, operation);
                for (Mir2ProtocolPacket packet : chunk) {
                    for (int terminalIdent : terminalIdents) {
                        if (packet.ident == terminalIdent) return collected;
                    }
                }
            }
        } catch (IOException failure) {
            synchronized (this) {
                if (socket == active) closeAfterFailure();
            }
            throw failure;
        } finally {
            synchronized (this) {
                if (socket == active && isConnected()) active.setSoTimeout(previousTimeout);
            }
        }
    }

    private static void appendExchangePackets(List<Mir2ProtocolPacket> collected,
                                               List<Mir2ProtocolPacket> incoming,
                                               String operation) throws IOException {
        if (incoming == null || incoming.isEmpty()) return;
        if (incoming.size() > MAX_EXCHANGE_PACKETS - collected.size()) {
            throw new IOException(operation + " exceeded the " + MAX_EXCHANGE_PACKETS
                    + " packet exchange limit");
        }
        collected.addAll(incoming);
    }

    /**
     * Sends one request and waits for the next complete server packet(s).
     * Exchanges are serialized so two callers cannot consume each other's replies.
     * The transport monitor is never held across blocking reads, so close() can interrupt
     * an in-flight exchange. The original socket read timeout is restored afterward.
     */
    public List<Mir2ProtocolPacket> exchangeRequest(int ident, int recog, int param, int tag,
                                                     int series, byte[] encodedBody,
                                                     int responseTimeoutMs) throws IOException {
        return exchangeRequest(ident, recog, param, tag, series, encodedBody,
                responseTimeoutMs, 1);
    }

    /** Waits for a minimum number of complete packets, useful for multi-packet gate transitions. */
    public List<Mir2ProtocolPacket> exchangeRequest(int ident, int recog, int param, int tag,
                                                     int series, byte[] encodedBody,
                                                     int responseTimeoutMs, int minimumPackets)
            throws IOException {
        if (responseTimeoutMs < 1 || minimumPackets < 1 || minimumPackets > MAX_EXCHANGE_PACKETS) {
            throw new IllegalArgumentException("response timeout and packet count must be within 1.."
                    + MAX_EXCHANGE_PACKETS);
        }
        synchronized (exchangeLock) {
            final Socket active;
            final int previousTimeout;
            synchronized (this) {
                ensureConnected();
                active = socket;
                previousTimeout = active.getSoTimeout();
            }
            long deadline = System.nanoTime() + responseTimeoutMs * 1_000_000L;
            List<Mir2ProtocolPacket> collected = new java.util.ArrayList<>();
            try {
                sendRequest(ident, recog, param, tag, series, encodedBody);
                while (collected.size() < minimumPackets) {
                    long remainingNanos = deadline - System.nanoTime();
                    if (remainingNanos <= 0) {
                        throw new SocketTimeoutException("timed out waiting for " + minimumPackets
                                + " MIR2 gate response packets");
                    }
                    long remainingMs = Math.max(1L,
                            (remainingNanos + 999_999L) / 1_000_000L);
                    synchronized (this) {
                        if (socket != active || !isConnected()) {
                            throw new IOException("MIR2 gate connection was closed during exchange");
                        }
                        active.setSoTimeout((int) Math.min(Integer.MAX_VALUE, remainingMs));
                    }
                    appendExchangePackets(collected, readPackets(), "MIR2 gate response");
                }
                return collected;
            } catch (IOException failure) {
                // A request may have reached the gate even if its reply timed out.
                // Retire this stream so a late reply cannot be mistaken for the next request.
                synchronized (this) {
                    if (socket == active) closeAfterFailure();
                }
                throw failure;
            } finally {
                synchronized (this) {
                    if (socket == active && isConnected()) active.setSoTimeout(previousTimeout);
                }
            }
        }
    }

    /** Reads one socket chunk; the protocol decoder retains partial frames for the next call. */
    public List<Mir2ProtocolPacket> readPackets() throws IOException {
        synchronized (exchangeLock) {
            return readPacketsLocked();
        }
    }

    /**
     * Reads one event-poll interval while holding the same exchange lock as
     * request/response operations. This prevents the receiver from changing
     * SO_TIMEOUT in the middle of a login, movement, or attack acknowledgement.
     */
    public List<Mir2ProtocolPacket> readPackets(int timeoutMs) throws IOException {
        if (timeoutMs < 1 || timeoutMs > 60000) {
            throw new IllegalArgumentException("event read timeout must be in 1..60000 ms");
        }
        synchronized (exchangeLock) {
            final Socket activeSocket;
            final int previousTimeout;
            synchronized (this) {
                ensureConnected();
                activeSocket = socket;
                previousTimeout = readTimeoutMs;
                activeSocket.setSoTimeout(timeoutMs);
                readTimeoutMs = timeoutMs;
            }
            try {
                return readPacketsLocked();
            } finally {
                synchronized (this) {
                    if (socket == activeSocket && isConnected()) {
                        activeSocket.setSoTimeout(previousTimeout);
                        readTimeoutMs = previousTimeout;
                    }
                }
            }
        }
    }

    private List<Mir2ProtocolPacket> readPacketsLocked() throws IOException {
        final InputStream stream;
        final Socket activeSocket;
        synchronized (this) {
            ensureConnected();
            stream = input;
            activeSocket = socket;
        }
        byte[] buffer = new byte[8192];
        final int count;
        try {
            // Do not hold this transport's monitor during a blocking read: close()
            // must remain able to close the socket and unblock this operation.
            count = stream.read(buffer);
        } catch (SocketTimeoutException timeout) {
            throw timeout;
        } catch (IOException failure) {
            synchronized (this) {
                if (socket == activeSocket) closeAfterFailure();
            }
            throw failure;
        }
        if (count < 0) {
            synchronized (this) {
                if (socket == activeSocket) closeAfterFailure();
            }
            throw new IOException("MIR2 gate closed the connection");
        }
        if (count == 0) return Collections.emptyList();
        byte[] chunk = new byte[count];
        System.arraycopy(buffer, 0, chunk, 0, count);
        synchronized (this) {
            if (socket != activeSocket) throw new IOException("MIR2 gate connection was replaced during read");
            return protocol.receive(chunk);
        }
    }

    public synchronized int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    /** Temporarily adjusts the active socket timeout for a worker-thread event poll. */
    public synchronized void setReadTimeoutMs(int timeoutMs) throws IOException {
        if (timeoutMs < 0) throw new IllegalArgumentException("read timeout cannot be negative");
        if (socket == null || socket.isClosed()) throw new IOException("MIR2 gate is not connected");
        socket.setSoTimeout(timeoutMs);
        readTimeoutMs = timeoutMs;
    }

    private void ensureConnected() throws IOException {
        if (!isConnected() || input == null || output == null) {
            throw new IOException("MIR2 gate is not connected");
        }
    }

    private void closeAfterFailure() {
        try { close(); } catch (IOException ignored) { }
    }

    @Override public synchronized void close() throws IOException {
        Socket old = socket;
        socket = null;
        input = null;
        output = null;
        protocol.reset();
        if (old != null) old.close();
    }
}
