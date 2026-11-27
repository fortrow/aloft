package io.extendedweb.aloft.lib.modules;

import java.util.Collections;
import java.util.Map;

/**
 * Extension point for custom client↔server communication protocols supplied by an {@link AloftModule},
 * such as WebSockets ({@code ::ws}), Server-Sent Events (SSE), encrypted API envelopes, or binary RPC.
 *
 * <p>A transport can both expose its own endpoint (e.g. {@code /ws/aloft}) and intercept/transform
 * payloads or broadcast server-side events (including per-session static model updates) to connected clients.
 */
public interface AloftTransport {

    /**
     * Protocol identifier (e.g. {@code "websocket"}, {@code "sse"}, {@code "encrypted-api"}).
     */
    String getProtocolId();

    /**
     * Endpoint path mounted by the Aloft HTTP server (e.g. {@code "/ws"}, {@code "/events"}, or {@code "/state"}
     * when wrapping the state transport). Return {@code null} if this transport only wraps existing HTTP routes.
     */
    default String getEndpointPath() {
        return null;
    }

    /**
     * Whether this transport supports full-duplex server-to-client push (WebSockets, SSE).
     */
    default boolean supportsServerPush() {
        return false;
    }

    /**
     * Called when the server starts and mounts this transport.
     */
    default void onMount(AloftModuleContext context) {
    }

    /**
     * Called when a client establishes a persistent transport channel (e.g., WebSocket open / SSE connect).
     */
    default void onConnect(Session session) {
    }

    /**
     * Called when a client sends a message over this transport.
     */
    default void onMessage(Session session, Envelope message) {
    }

    /**
     * Called when a client disconnects.
     */
    default void onDisconnect(Session session, String reason) {
    }

    /**
     * Optional hook to decode / decrypt an inbound API or {@code /state} payload before Aloft processes it.
     */
    default byte[] decodeInbound(byte[] rawBody, Map<String, String> headers, String sessionId) throws Exception {
        return rawBody;
    }

    /**
     * Optional hook to encode / encrypt an outbound API or {@code /state} payload before sending to the client.
     */
    default byte[] encodeOutbound(byte[] plainBody, Map<String, String> headers, String sessionId) throws Exception {
        return plainBody;
    }

    /**
     * Optional client-side JavaScript adapter injected automatically so {@code window.Aloft} communicates
     * over this transport seamlessly (for example swapping {@code fetch('/state')} for WebSocket or encrypted fetch).
     */
    default AloftClientAsset getClientAdapter(AloftModuleContext context) {
        return null;
    }

    /**
     * Represents a connected client channel for push transports (WebSocket / SSE).
     */
    interface Session {
        String getConnectionId();
        String getAloftSessionId();
        String getUserId();
        boolean isOpen();
        void sendText(String payload);
        void sendBinary(byte[] payload);
        void close(int code, String reason);
    }

    /**
     * Structured transport frame / message.
     */
    final class Envelope {
        private final String channel;
        private final String event;
        private final String payload;
        private final Map<String, String> headers;

        public Envelope(String channel, String event, String payload, Map<String, String> headers) {
            this.channel = channel != null ? channel : "default";
            this.event = event != null ? event : "message";
            this.payload = payload != null ? payload : "";
            this.headers = headers == null ? Collections.emptyMap() : Collections.unmodifiableMap(headers);
        }

        public String getChannel() { return channel; }
        public String getEvent() { return event; }
        public String getPayload() { return payload; }
        public Map<String, String> getHeaders() { return headers; }
    }
}
