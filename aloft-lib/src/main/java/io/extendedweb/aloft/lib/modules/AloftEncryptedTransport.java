package io.extendedweb.aloft.lib.modules;

import java.util.Map;

/**
 * Convenience abstract base class for modules implementing an encrypted API / state transport
 * (for example AES-GCM, ChaCha20-Poly1305, or ECDH per-session key exchange over HTTP or WebSocket).
 *
 * <p>Subclasses only implement {@link #encryptPayload(byte[], String, Map)} and
 * {@link #decryptPayload(byte[], String, Map)} plus an optional client-side JS crypto adapter.
 */
public abstract class AloftEncryptedTransport implements AloftTransport {

    public static final String DEFAULT_HEADER = "X-Aloft-Encrypted";

    @Override
    public String getProtocolId() {
        return "encrypted-api";
    }

    /**
     * Header name used to negotiate / identify encrypted requests and responses.
     */
    public String getEncryptionHeaderName() {
        return DEFAULT_HEADER;
    }

    /**
     * Returns whether this request should pass through encryption/decryption.
     */
    protected boolean shouldProcess(Map<String, String> headers) {
        if (headers == null) return true;
        for (Map.Entry<String, String> e : headers.entrySet()) {
            if (e.getKey().equalsIgnoreCase(getEncryptionHeaderName())) {
                return !"false".equalsIgnoreCase(e.getValue()) && !"0".equals(e.getValue());
            }
        }
        return requireEncryptionByDefault();
    }

    /**
     * If {@code true}, all traffic on bound routes is encrypted even if the header is omitted.
     */
    protected boolean requireEncryptionByDefault() {
        return true;
    }

    protected abstract byte[] decryptPayload(byte[] cipherBytes, String sessionId, Map<String, String> headers) throws Exception;

    protected abstract byte[] encryptPayload(byte[] plainBytes, String sessionId, Map<String, String> headers) throws Exception;

    @Override
    public final byte[] decodeInbound(byte[] rawBody, Map<String, String> headers, String sessionId) throws Exception {
        if (rawBody == null || rawBody.length == 0 || !shouldProcess(headers)) return rawBody;
        return decryptPayload(rawBody, sessionId, headers);
    }

    @Override
    public final byte[] encodeOutbound(byte[] plainBody, Map<String, String> headers, String sessionId) throws Exception {
        if (plainBody == null || plainBody.length == 0 || !shouldProcess(headers)) return plainBody;
        return encryptPayload(plainBody, sessionId, headers);
    }
}
