package io.extendedweb.aloft.server.base.http.engine;

import io.extendedweb.aloft.lib.modules.AloftTransport;
import org.eclipse.jetty.io.AbstractConnection;
import org.eclipse.jetty.io.Connection;
import org.eclipse.jetty.io.EndPoint;
import org.eclipse.jetty.util.BufferUtil;
import org.eclipse.jetty.util.Callback;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Zero-dependency RFC 6455 WebSocket connection running directly on Jetty 12 Core
 * ({@link AbstractConnection} + {@link Connection.UpgradeTo}), bridging seamlessly to
 * {@link AloftTransport} and {@link AloftTransport.Session}.
 */
public final class AloftWebSocketConnection extends AbstractConnection
        implements Connection.UpgradeTo, AloftTransport.Session {

    private static final String WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
    private static final int MAX_FRAME_BYTES = 2 * 1024 * 1024;

    private final String connectionId = UUID.randomUUID().toString();
    private final String aloftSessionId;
    private final String userId;
    private final AloftTransport transport;
    private final AtomicBoolean open = new AtomicBoolean(false);
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final Object writeLock = new Object();

    // Streaming frame accumulation buffer
    private byte[] readAcc = new byte[0];
    private int fragmentedOpcode = -1;
    private final ByteArrayOutputStream fragmentBuffer = new ByteArrayOutputStream();

    public AloftWebSocketConnection(EndPoint endPoint,
                                    Executor executor,
                                    String aloftSessionId,
                                    String userId,
                                    AloftTransport transport) {
        super(endPoint, executor);
        this.aloftSessionId = aloftSessionId;
        this.userId = userId;
        this.transport = transport;
    }

    public static String computeAcceptKey(String secWebSocketKey) {
        try {
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            byte[] digest = sha1.digest((secWebSocketKey.trim() + WS_GUID).getBytes(StandardCharsets.ISO_8859_1));
            return Base64.getEncoder().encodeToString(digest);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-1 unavailable", e);
        }
    }

    @Override
    public void onUpgradeTo(ByteBuffer buffer) {
        if (buffer != null && buffer.hasRemaining()) {
            byte[] initial = new byte[buffer.remaining()];
            buffer.get(initial);
            appendReadBytes(initial, initial.length);
        }
    }

    @Override
    public void onOpen() {
        super.onOpen();
        if (open.compareAndSet(false, true)) {
            try {
                transport.onConnect(this);
            } catch (Exception ignored) { }
        }
        processAccumulatedFrames();
        if (isOpen()) {
            fillInterested();
        }
    }

    @Override
    public void onClose(Throwable cause) {
        super.onClose(cause);
        markClosed(cause != null ? cause.getMessage() : "closed");
    }

    @Override
    public void onFillable() {
        ByteBuffer buf = BufferUtil.allocate(8192);
        try {
            while (isOpen()) {
                BufferUtil.clear(buf);
                int filled = getEndPoint().fill(buf);
                if (filled > 0) {
                    byte[] chunk = new byte[buf.remaining()];
                    buf.get(chunk);
                    appendReadBytes(chunk, chunk.length);
                    processAccumulatedFrames();
                } else if (filled == 0) {
                    if (isOpen()) fillInterested();
                    return;
                } else {
                    markClosed("eof");
                    getEndPoint().close();
                    return;
                }
            }
        } catch (Throwable t) {
            markClosed(t.getMessage());
            getEndPoint().close();
        }
    }

    private void appendReadBytes(byte[] chunk, int len) {
        if (len <= 0) return;
        byte[] next = new byte[readAcc.length + len];
        System.arraycopy(readAcc, 0, next, 0, readAcc.length);
        System.arraycopy(chunk, 0, next, readAcc.length, len);
        readAcc = next;
    }

    private void processAccumulatedFrames() {
        int offset = 0;
        while (readAcc.length - offset >= 2 && isOpen()) {
            int b0 = readAcc[offset] & 0xFF;
            int b1 = readAcc[offset + 1] & 0xFF;
            boolean fin = (b0 & 0x80) != 0;
            int opcode = b0 & 0x0F;
            boolean masked = (b1 & 0x80) != 0;
            long payloadLen = b1 & 0x7F;
            int pos = offset + 2;

            if (payloadLen == 126) {
                if (readAcc.length - pos < 2) break;
                payloadLen = ((readAcc[pos] & 0xFF) << 8) | (readAcc[pos + 1] & 0xFF);
                pos += 2;
            } else if (payloadLen == 127) {
                if (readAcc.length - pos < 8) break;
                payloadLen = 0;
                for (int i = 0; i < 8; i++) {
                    payloadLen = (payloadLen << 8) | (readAcc[pos + i] & 0xFF);
                }
                pos += 8;
            }

            if (payloadLen < 0 || payloadLen > MAX_FRAME_BYTES) {
                close(1009, "Frame too large");
                return;
            }

            int maskBytes = masked ? 4 : 0;
            if (readAcc.length - pos < maskBytes + payloadLen) {
                break; // wait for remaining bytes
            }

            byte[] maskKey = null;
            if (masked) {
                maskKey = new byte[]{readAcc[pos], readAcc[pos + 1], readAcc[pos + 2], readAcc[pos + 3]};
                pos += 4;
            }

            int pLen = (int) payloadLen;
            byte[] payload = new byte[pLen];
            System.arraycopy(readAcc, pos, payload, 0, pLen);
            if (masked && maskKey != null) {
                for (int i = 0; i < pLen; i++) {
                    payload[i] = (byte) (payload[i] ^ maskKey[i & 3]);
                }
            }
            offset = pos + pLen;
            handleFrame(fin, opcode, payload);
        }

        if (offset > 0) {
            int remaining = readAcc.length - offset;
            if (remaining <= 0) {
                readAcc = new byte[0];
            } else {
                byte[] next = new byte[remaining];
                System.arraycopy(readAcc, offset, next, 0, remaining);
                readAcc = next;
            }
        }
    }

    private void handleFrame(boolean fin, int opcode, byte[] payload) {
        switch (opcode) {
            case 0x8 -> { // Close
                sendFrame(0x8, payload.length >= 2 ? new byte[]{payload[0], payload[1]} : new byte[0]);
                markClosed("client-close");
                getEndPoint().close();
            }
            case 0x9 -> { // Ping -> reply with Pong
                sendFrame(0xA, payload);
            }
            case 0xA -> { // Pong
                // no-op
            }
            case 0x1, 0x2 -> { // Text or Binary
                if (fin) {
                    deliverMessage(opcode, payload);
                } else {
                    fragmentedOpcode = opcode;
                    fragmentBuffer.reset();
                    fragmentBuffer.writeBytes(payload);
                }
            }
            case 0x0 -> { // Continuation
                if (fragmentedOpcode != -1) {
                    fragmentBuffer.writeBytes(payload);
                    if (fin) {
                        byte[] complete = fragmentBuffer.toByteArray();
                        int op = fragmentedOpcode;
                        fragmentedOpcode = -1;
                        fragmentBuffer.reset();
                        deliverMessage(op, complete);
                    }
                }
            }
            default -> close(1002, "Unsupported opcode");
        }
    }

    private void deliverMessage(int opcode, byte[] payload) {
        String text = opcode == 0x1
                ? new String(payload, StandardCharsets.UTF_8)
                : Base64.getEncoder().encodeToString(payload);
        AloftTransport.Envelope env = new AloftTransport.Envelope("ws", opcode == 0x1 ? "text" : "binary", text, Collections.emptyMap());
        try {
            transport.onMessage(this, env);
        } catch (Exception ignored) { }
    }

    private void sendFrame(int opcode, byte[] payload) {
        if (!isOpen() && opcode != 0x8) return;
        byte[] data = payload == null ? new byte[0] : payload;
        int len = data.length;
        int headerLen = 2 + (len <= 125 ? 0 : (len <= 65535 ? 2 : 8));
        ByteBuffer frame = ByteBuffer.allocate(headerLen + len);
        frame.put((byte) (0x80 | (opcode & 0x0F)));
        if (len <= 125) {
            frame.put((byte) len);
        } else if (len <= 65535) {
            frame.put((byte) 126);
            frame.put((byte) ((len >> 8) & 0xFF));
            frame.put((byte) (len & 0xFF));
        } else {
            frame.put((byte) 127);
            frame.putLong(len);
        }
        frame.put(data);
        frame.flip();
        synchronized (writeLock) {
            try {
                Callback.Completable cb = new Callback.Completable();
                getEndPoint().write(cb, frame);
                cb.get();
            } catch (Throwable t) {
                markClosed(t.getMessage());
            }
        }
    }

    private void markClosed(String reason) {
        open.set(false);
        if (closed.compareAndSet(false, true)) {
            try {
                transport.onDisconnect(this, reason != null ? reason : "closed");
            } catch (Exception ignored) { }
        }
    }

    @Override public String getConnectionId() { return connectionId; }
    @Override public String getAloftSessionId() { return aloftSessionId; }
    @Override public String getUserId() { return userId; }
    @Override public boolean isOpen() { return open.get() && !closed.get() && getEndPoint().isOpen(); }

    @Override
    public void sendText(String payload) {
        if (!isOpen() || payload == null) return;
        sendFrame(0x1, payload.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public void sendBinary(byte[] payload) {
        if (!isOpen() || payload == null) return;
        sendFrame(0x2, payload);
    }

    @Override
    public void close(int code, String reason) {
        if (!closed.get()) {
            byte[] rBytes = reason == null ? new byte[0] : reason.getBytes(StandardCharsets.UTF_8);
            byte[] payload = new byte[2 + rBytes.length];
            payload[0] = (byte) ((code >> 8) & 0xFF);
            payload[1] = (byte) (code & 0xFF);
            System.arraycopy(rBytes, 0, payload, 2, rBytes.length);
            sendFrame(0x8, payload);
        }
        markClosed(reason);
        getEndPoint().close();
    }
}
