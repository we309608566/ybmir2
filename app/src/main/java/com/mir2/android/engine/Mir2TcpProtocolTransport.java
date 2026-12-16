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
    private final Mir2ProtocolConnection protocol = new Mir2ProtocolConnection();
    private Socket socket;
    private InputStream input;
    private OutputStream output;
    private int readTimeoutMs;

    public synchronized boolean isConnected() {
        return socket != null && socket.isConnected() && !socket.isClosed()
                && !socket.isInputShutdown() && !socket.isOutputShutdown();
    }

    public synchronized void connect(String host, int port, int connectTimeoutMs,
                                      int readTimeoutMs) throws IOException {
        if (host == null || host.trim().isEmpty()) throw new IllegalArgumentException("host is empty");
        if (port < 1 || port > 65535) throw new IllegalArgumentException("invalid port");
        if (connectTimeoutMs < 1 || readTimeoutMs < 0) throw new IllegalArgumentException("invalid timeout");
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

    public synchronized void sendRequest(int ident, int recog, int param, int tag,
                                         int series, byte[] encodedBody) throws IOException {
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

    /** Reads one socket chunk; the protocol decoder retains partial frames for the next call. */
    public synchronized List<Mir2ProtocolPacket> readPackets() throws IOException {
        ensureConnected();
        byte[] buffer = new byte[8192];
        final int count;
        try {
            count = input.read(buffer);
        } catch (SocketTimeoutException timeout) {
            throw timeout;
        } catch (IOException failure) {
            closeAfterFailure();
            throw failure;
        }
        if (count < 0) {
            closeAfterFailure();
            throw new IOException("MIR2 gate closed the connection");
        }
        if (count == 0) return Collections.emptyList();
        byte[] chunk = new byte[count];
        System.arraycopy(buffer, 0, chunk, 0, count);
        return protocol.receive(chunk);
    }

    public synchronized int getReadTimeoutMs() {
        return readTimeoutMs;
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
