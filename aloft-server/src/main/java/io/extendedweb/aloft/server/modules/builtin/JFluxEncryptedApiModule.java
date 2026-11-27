package io.extendedweb.aloft.server.modules.builtin;

import com.fortrow.jflux.crypto.Cryptography;
import com.fortrow.jflux.crypto.builtin.AES;
import com.fortrow.jflux.crypto.builtin.HKDF;
import com.fortrow.jflux.http.api.server.encryption.APIKeys;
import com.fortrow.jflux.http.api.server.encryption.EncryptedApiCryptoSuite;
import com.fortrow.jflux.http.api.server.encryption.EncryptedApiKeyPairs;
import io.extendedweb.aloft.lib.modules.*;
import io.extendedweb.aloft.server.compiler.runtime.AloftCallableRuntime;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;

import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * First-party Encrypted API Transport module ({@code @extendedweb/encrypted-api}) built on the
 * **standard JFlux 1.2.1 Encrypted API cryptography stack**:
 * <ul>
 *   <li>{@link EncryptedApiCryptoSuite} supporting both classical {@code RSA_2048} and post-quantum
 *       NIST FIPS 203 {@code ML_KEM_512}, {@code ML_KEM_768}, and {@code ML_KEM_1024} key encapsulation
 *       ({@link EncryptedApiCryptoSuite#seal(byte[], PublicKey)} / {@link EncryptedApiCryptoSuite#open(String, PrivateKey)})</li>
 *   <li>Standard JFlux headers {@code X-JFlux-Crypto-Suite}, {@code X-JFlux-Client-Public-Key},
 *       {@code X-JFlux-Encrypted}, and {@code X-JFlux-Key-Id}</li>
 *   <li>Per-session AES-256-GCM symmetric keys derived via JFlux {@link HKDF#deriveKey(byte[], byte[], byte[], int)}
 *       and authenticated payload encryption via JFlux {@link AES#gcm(byte[], byte[], byte[], byte[], boolean)}
 *       bound with session AAD</li>
 *   <li>Standard JFlux {@link APIKeys} key generation &amp; {@link EncryptedApiKeyPairs} key-set lifecycle</li>
 * </ul>
 *
 * <p>Mounts:
 * <ul>
 *   <li>{@code GET /__aloft/jflux/keys}: exposes server {@code keySetId}, active {@code suite}, supported suites,
 *       and Base64-encoded server public key.</li>
 *   <li>{@code POST /__aloft/jflux/handshake}: negotiates a per-session JFlux symmetric key using either
 *       {@code sealedSessionSecret} (sealed with server public key via {@code EncryptedApiCryptoSuite.seal})
 *       or client public key ({@code X-JFlux-Client-Public-Key}), returning a sealed server session key envelope.</li>
 * </ul>
 */
public class JFluxEncryptedApiModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/encrypted-api";
    public static final String ENCRYPTED_HEADER = "X-JFlux-Encrypted";
    public static final String KEY_ID_HEADER = "X-JFlux-Key-Id";

    private final JFluxEncryptedTransport transport = new JFluxEncryptedTransport();

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft JFlux Encrypted API")
                .description("Standard JFlux 1.2.1 Encrypted API transport (RSA-2048 & Post-Quantum ML-KEM + HKDF + AES-256-GCM)")
                .author("ExtendedWeb")
                .keyword("jflux")
                .keyword("encryption")
                .keyword("post-quantum")
                .keyword("ml-kem")
                .build();
    }

    @Override
    public void onLoad(AloftModuleContext context) {
        super.onLoad(context);
        if (context != null) {
            boolean reqByDef = context.getConfigBoolean("requireByDefault", false);
            String suiteId = context.getConfigString("suite", "ml-kem-768");
            transport.configure(suiteId, reqByDef);
            context.registerService(JFluxEncryptedTransport.class, transport);
            context.registerService(JFluxEncryptedApiModule.class, this);
        }
    }

    @Override
    public List<AloftTransport> getTransports() {
        return List.of(transport);
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new JFluxCryptoBridge(transport));
    }

    @Override
    public List<AloftModuleRoute> getRoutes(AloftModuleContext context) {
        return List.of(
                AloftModuleRoute.get("/__aloft/jflux/keys", (req, ctx) -> {
                    String reqSuite = req.queryParams() != null ? req.queryParams().get("suite") : null;
                    if ((reqSuite == null || reqSuite.isBlank()) && req.headers() != null) {
                        reqSuite = req.headers().get(EncryptedApiCryptoSuite.SUITE_HEADER);
                    }
                    EncryptedApiCryptoSuite suite = transport.resolveSuite(reqSuite);
                    JFluxEncryptedTransport.SuiteKeyPair kp = transport.getOrCreateSuiteKeyPair(suite);
                    Map<String, Object> out = new LinkedHashMap<>();
                    out.put("ok", true);
                    out.put("keySetId", kp.keySetId());
                    out.put("suite", suite.id());
                    out.put("postQuantum", suite.isPostQuantum());
                    out.put("publicKey", Base64.getEncoder().encodeToString(kp.publicKeyBytes()));
                    out.put("supportedSuites", transport.getSupportedSuiteIds());
                    return AloftModuleRoute.RouteResponse.okJson(AloftCallableRuntime.serializeToJson(out));
                }),
                AloftModuleRoute.post("/__aloft/jflux/handshake", (req, ctx) -> {
                    String raw = req.body() == null ? "" : new String(req.body(), StandardCharsets.UTF_8);
                    JSONObject body = raw.isBlank() ? new JSONObject() : (JSONObject) new JSONParser().parse(raw);

                    String suiteRaw = req.headers() != null ? req.headers().get(EncryptedApiCryptoSuite.SUITE_HEADER) : null;
                    if ((suiteRaw == null || suiteRaw.isBlank()) && body.get("suite") != null) {
                        suiteRaw = String.valueOf(body.get("suite"));
                    }
                    EncryptedApiCryptoSuite suite = transport.resolveSuite(suiteRaw);
                    JFluxEncryptedTransport.SuiteKeyPair serverKp = transport.getOrCreateSuiteKeyPair(suite);

                    String sessionKeyId = "jfk-" + Cryptography.defaults().shortId(UUID.randomUUID().toString());
                    byte[] rawSecret;
                    String sealedForClient = null;

                    if (body.get("sealedSessionSecret") != null && !String.valueOf(body.get("sealedSessionSecret")).isBlank()) {
                        // Client sealed a random secret with server's JFlux public key (RSA-2048 or ML-KEM)
                        String sealed = String.valueOf(body.get("sealedSessionSecret"));
                        rawSecret = EncryptedApiCryptoSuite.open(sealed, serverKp.privateKey());
                    } else {
                        // Server generates fresh JFlux secret & seals it to client's public key
                        String clientPubB64 = req.headers() != null ? req.headers().get(EncryptedApiCryptoSuite.CLIENT_KEY_HEADER) : null;
                        if ((clientPubB64 == null || clientPubB64.isBlank()) && body.get("clientPublicKey") != null) {
                            clientPubB64 = String.valueOf(body.get("clientPublicKey"));
                        }
                        if (clientPubB64 == null || clientPubB64.isBlank()) {
                            return AloftModuleRoute.RouteResponse.json(400,
                                    "{\"ok\":false,\"error\":\"Provide sealedSessionSecret or X-JFlux-Client-Public-Key\"}");
                        }
                        byte[] clientPubBytes = Base64.getDecoder().decode(clientPubB64.trim());
                        PublicKey clientPub = suite.publicKey(clientPubBytes);
                        rawSecret = Cryptography.defaults().randomBytes(32);
                        sealedForClient = EncryptedApiCryptoSuite.seal(rawSecret, clientPub);
                    }

                    byte[] salt = sessionKeyId.getBytes(StandardCharsets.UTF_8);
                    byte[] aesKey = HKDF.deriveKey(rawSecret, salt, "jflux-encrypted-api-v1".getBytes(StandardCharsets.UTF_8), 32);
                    transport.storeSessionKey(sessionKeyId, suite, aesKey, req.sessionId());

                    Map<String, Object> out = new LinkedHashMap<>();
                    out.put("ok", true);
                    out.put("keyId", sessionKeyId);
                    out.put("suite", suite.id());
                    out.put("postQuantum", suite.isPostQuantum());
                    out.put("header", ENCRYPTED_HEADER);
                    out.put("keyIdHeader", KEY_ID_HEADER);
                    if (sealedForClient != null) out.put("sealedSessionKey", sealedForClient);
                    return AloftModuleRoute.RouteResponse.okJson(AloftCallableRuntime.serializeToJson(out));
                })
        );
    }

    public JFluxEncryptedTransport getTransport() {
        return transport;
    }

    // =========================================================================
    // Standard JFlux 1.2.1 AloftEncryptedTransport implementation
    // =========================================================================

    public static final class JFluxEncryptedTransport extends AloftEncryptedTransport {

        public record SuiteKeyPair(String keySetId, EncryptedApiCryptoSuite suite,
                                   byte[] publicKeyBytes, PublicKey publicKey, PrivateKey privateKey) {}

        public record SessionKeyEntry(String keyId, EncryptedApiCryptoSuite suite, byte[] aes256Key, String aloftSessionId) {}

        private volatile EncryptedApiCryptoSuite defaultSuite = EncryptedApiCryptoSuite.RSA_2048;
        private volatile boolean requireByDefault = false;
        private final Map<EncryptedApiCryptoSuite, SuiteKeyPair> suiteKeyPairs = new ConcurrentHashMap<>();
        private final Map<String, SessionKeyEntry> sessionKeysByKeyId = new ConcurrentHashMap<>();
        private final Map<String, SessionKeyEntry> sessionKeysByAloftSession = new ConcurrentHashMap<>();

        public JFluxEncryptedTransport() {
            // Initialize RSA-2048 immediately; post-quantum ML-KEM pairs initialize lazily on demand
            getOrCreateSuiteKeyPair(EncryptedApiCryptoSuite.RSA_2048);
        }

        public void configure(String suiteId, boolean requireByDefault) {
            this.requireByDefault = requireByDefault;
            this.defaultSuite = resolveSuite(suiteId);
            getOrCreateSuiteKeyPair(this.defaultSuite);
        }

        @Override public String getProtocolId() { return "jflux-encrypted-api"; }
        @Override public String getEndpointPath() { return "/state"; }
        @Override public String getEncryptionHeaderName() { return ENCRYPTED_HEADER; }
        @Override protected boolean requireEncryptionByDefault() { return requireByDefault; }

        public List<String> getSupportedSuiteIds() {
            List<String> out = new ArrayList<>();
            for (EncryptedApiCryptoSuite s : EncryptedApiCryptoSuite.values()) {
                try {
                    s.requireAvailable();
                    out.add(s.id());
                } catch (Throwable ignored) { }
            }
            return out;
        }

        public EncryptedApiCryptoSuite resolveSuite(String id) {
            if (id != null && !id.isBlank()) {
                try {
                    EncryptedApiCryptoSuite s = EncryptedApiCryptoSuite.fromId(id.trim());
                    s.requireAvailable();
                    return s;
                } catch (Throwable ignored) { }
            }
            return defaultSuite;
        }

        public SuiteKeyPair getOrCreateSuiteKeyPair(EncryptedApiCryptoSuite suite) {
            return suiteKeyPairs.computeIfAbsent(suite, s -> {
                byte[][] pair = s.generateKeyPair();
                PublicKey pub = s.publicKey(pair[0]);
                PrivateKey priv = s.privateKey(pair[1]);
                String keySetId = "jfks-" + Cryptography.defaults().shortId(s.id() + "-" + System.nanoTime());
                return new SuiteKeyPair(keySetId, s, pair[0], pub, priv);
            });
        }

        public void storeSessionKey(String keyId, EncryptedApiCryptoSuite suite, byte[] aes256Key, String aloftSessionId) {
            SessionKeyEntry entry = new SessionKeyEntry(keyId, suite, aes256Key, aloftSessionId);
            sessionKeysByKeyId.put(keyId, entry);
            if (aloftSessionId != null && !aloftSessionId.isBlank()) {
                sessionKeysByAloftSession.put(aloftSessionId, entry);
            }
        }

        public SessionKeyEntry resolveSessionKey(String sessionId, Map<String, String> headers) {
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    if (e.getKey().equalsIgnoreCase(KEY_ID_HEADER)) {
                        SessionKeyEntry found = sessionKeysByKeyId.get(e.getValue().trim());
                        if (found != null) return found;
                    }
                }
            }
            if (sessionId != null) {
                return sessionKeysByAloftSession.get(sessionId);
            }
            return null;
        }

        public static byte[] buildAad(String keyId, String suiteId) {
            return ("jflux-aloft-v1|" + keyId + "|" + suiteId).getBytes(StandardCharsets.UTF_8);
        }

        public static String encryptJsonEnvelope(byte[] plainBytes, SessionKeyEntry entry) {
            byte[] iv = Cryptography.defaults().randomBytes(12);
            byte[] aad = buildAad(entry.keyId(), entry.suite().id());
            byte[] ct = AES.gcm(plainBytes, entry.aes256Key(), iv, aad, true);
            Map<String, Object> env = new LinkedHashMap<>();
            env.put("v", 1);
            env.put("jflux", true);
            env.put("suite", entry.suite().id());
            env.put("keyId", entry.keyId());
            env.put("iv", Base64.getEncoder().encodeToString(iv));
            env.put("ciphertext", Base64.getEncoder().encodeToString(ct));
            return AloftCallableRuntime.serializeToJson(env);
        }

        public static byte[] decryptJsonEnvelope(byte[] envelopeBytes, SessionKeyEntry entry) throws Exception {
            String raw = new String(envelopeBytes, StandardCharsets.UTF_8);
            JSONObject env = (JSONObject) new JSONParser().parse(raw);
            byte[] iv = Base64.getDecoder().decode(String.valueOf(env.get("iv")));
            byte[] ct = Base64.getDecoder().decode(String.valueOf(env.get("ciphertext")));
            byte[] aad = buildAad(entry.keyId(), entry.suite().id());
            return AES.gcm(ct, entry.aes256Key(), iv, aad, false);
        }

        @Override
        protected byte[] decryptPayload(byte[] cipherBytes, String sessionId, Map<String, String> headers) throws Exception {
            SessionKeyEntry entry = resolveSessionKey(sessionId, headers);
            if (entry == null) {
                throw new IllegalStateException("Missing JFlux encrypted session key (call /__aloft/jflux/handshake first)");
            }
            return decryptJsonEnvelope(cipherBytes, entry);
        }

        @Override
        protected byte[] encryptPayload(byte[] plainBytes, String sessionId, Map<String, String> headers) throws Exception {
            SessionKeyEntry entry = resolveSessionKey(sessionId, headers);
            if (entry == null) return plainBytes;
            return encryptJsonEnvelope(plainBytes, entry).getBytes(StandardCharsets.UTF_8);
        }

        @Override
        public AloftClientAsset getClientAdapter(AloftModuleContext context) {
            return AloftClientAsset.bundleJs("aloft-jflux-encrypted-api", 25, ctx -> """
                    (function () {
                      if (typeof window === 'undefined' || !window.Aloft) return;
                      var sessionKey = null;
                      var keyId = null;
                      var suite = 'rsa-2048';

                      function b64ToBytes(b64) {
                        var bin = atob(b64);
                        var arr = new Uint8Array(bin.length);
                        for (var i = 0; i < bin.length; i++) arr[i] = bin.charCodeAt(i);
                        return arr;
                      }
                      function bytesToB64(bytes) {
                        var bin = '';
                        for (var i = 0; i < bytes.length; i++) bin += String.fromCharCode(bytes[i]);
                        return btoa(bin);
                      }

                      async function handshake() {
                        var kRes = await fetch('/__aloft/jflux/keys?suite=rsa-2048');
                        var kInfo = await kRes.json();
                        suite = kInfo.suite || 'rsa-2048';
                        var rawSecret = crypto.getRandomValues(new Uint8Array(32));
                        var serverPub = await crypto.subtle.importKey(
                          'spki', b64ToBytes(kInfo.publicKey),
                          { name: 'RSA-OAEP', hash: 'SHA-256' }, false, ['encrypt']
                        );
                        var sealed = await crypto.subtle.encrypt({ name: 'RSA-OAEP' }, serverPub, rawSecret);
                        var hRes = await fetch('/__aloft/jflux/handshake', {
                          method: 'POST',
                          headers: { 'Content-Type': 'application/json', 'X-JFlux-Crypto-Suite': suite },
                          body: JSON.stringify({ suite: suite, sealedSessionSecret: bytesToB64(new Uint8Array(sealed)) })
                        });
                        var hInfo = await hRes.json();
                        keyId = hInfo.keyId;
                        var hkdfKey = await crypto.subtle.importKey('raw', rawSecret, 'HKDF', false, ['deriveKey']);
                        sessionKey = await crypto.subtle.deriveKey(
                          { name: 'HKDF', hash: 'SHA-256', salt: new TextEncoder().encode(keyId), info: new TextEncoder().encode('jflux-encrypted-api-v1') },
                          hkdfKey, { name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt']
                        );
                        return { ok: true, keyId: keyId, suite: suite };
                      }

                      async function encryptedFetch(url, payload) {
                        if (!sessionKey) await handshake();
                        var iv = crypto.getRandomValues(new Uint8Array(12));
                        var aad = new TextEncoder().encode('jflux-aloft-v1|' + keyId + '|' + suite);
                        var pt = new TextEncoder().encode(JSON.stringify(payload || {}));
                        var ct = await crypto.subtle.encrypt({ name: 'AES-GCM', iv: iv, additionalData: aad }, sessionKey, pt);
                        var res = await fetch(url, {
                          method: 'POST',
                          headers: { 'Content-Type': 'application/json', 'X-JFlux-Encrypted': 'true', 'X-JFlux-Key-Id': keyId },
                          body: JSON.stringify({ v: 1, jflux: true, suite: suite, keyId: keyId, iv: bytesToB64(iv), ciphertext: bytesToB64(new Uint8Array(ct)) })
                        });
                        var env = await res.json();
                        if (env && env.ciphertext && env.iv) {
                          var dec = await crypto.subtle.decrypt(
                            { name: 'AES-GCM', iv: b64ToBytes(env.iv), additionalData: aad },
                            sessionKey, b64ToBytes(env.ciphertext)
                          );
                          return JSON.parse(new TextDecoder().decode(dec));
                        }
                        return env;
                      }

                      window.Aloft.jflux = {
                        handshake: handshake,
                        postEncrypted: encryptedFetch,
                        isEstablished: function () { return !!sessionKey; },
                        getKeyId: function () { return keyId; }
                      };
                    })();
                    """);
        }
    }

    public static final class JFluxCryptoBridge extends AloftPlatformBridge {
        private final JFluxEncryptedTransport transport;

        JFluxCryptoBridge(JFluxEncryptedTransport transport) { this.transport = transport; }

        @Override public String getCapabilityId() { return "encrypted-api"; }
        @Override public String getAloftClassName() { return "JFluxCrypto"; }
        @Override public String getDescription() { return "Standard JFlux 1.2.1 Encrypted API (RSA-2048 / Post-Quantum ML-KEM + HKDF + AES-256-GCM)"; }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("supportedSuites")
                            .description("List available JFlux EncryptedApiCryptoSuite algorithms (including post-quantum ML-KEM)")
                            .returns("array")
                            .async(false)
                            .build(),
                    AloftCapabilityAction.builder("generateApiKeys")
                            .description("Generate a fresh JFlux APIKeys credential bundle (key, secret, PSK)")
                            .returns("object")
                            .async(false)
                            .build()
            );
        }

        @Override
        public Object invokeAction(String action, Map<String, Object> params, AloftModuleContext context) {
            return switch (action) {
                case "supportedSuites" -> transport.getSupportedSuiteIds();
                case "generateApiKeys" -> {
                    APIKeys.Keys k = APIKeys.generateKeys();
                    yield Map.of("ok", true, "key", k.getKey(), "hasSecret", k.getSecret() != null, "hasPsk", k.getPsk() != null);
                }
                default -> throw new UnsupportedOperationException("Unknown encrypted-api action: " + action);
            };
        }

        @Override
        public AloftTargetSpecs.IosSpec getIosSpec(AloftModuleContext context) {
            return AloftTargetSpecs.IosSpec.builder()
                    .framework("CryptoKit")
                    .swiftBridge("JFluxEncryptedApiBridge.swift", """
                            import Foundation
                            import CryptoKit

                            /// Auto-generated by @extendedweb/encrypted-api for iOS CryptoKit AES-256-GCM compatibility with JFlux 1.2.1.
                            @objc public final class AloftJFluxCryptoBridge: NSObject {
                                public static func sealAesGcm(plaintext: Data, keyBytes: Data, aad: Data) throws -> (iv: Data, ciphertextAndTag: Data) {
                                    let key = SymmetricKey(data: keyBytes)
                                    let nonce = AES.GCM.Nonce()
                                    let sealed = try AES.GCM.seal(plaintext, using: key, nonce: nonce, authenticating: aad)
                                    var combined = Data()
                                    combined.append(sealed.ciphertext)
                                    combined.append(sealed.tag)
                                    return (Data(nonce), combined)
                                }
                            }
                            """)
                    .build();
        }
    }
}
