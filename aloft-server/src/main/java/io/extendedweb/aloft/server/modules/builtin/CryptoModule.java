package io.extendedweb.aloft.server.modules.builtin;

import com.fortrow.jflux.crypto.Cryptography;
import com.fortrow.jflux.crypto.Password;
import com.fortrow.jflux.crypto.Rand;
import com.fortrow.jflux.crypto.adapters.EncapsulatedSecret;
import com.fortrow.jflux.crypto.builtin.*;
import com.fortrow.jflux.encoding.Hex;
import io.extendedweb.aloft.lib.modules.*;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.util.*;

/**
 * First-party Cryptography module ({@code @extendedweb/crypto}) powered by **JFlux 1.2.1**:
 * Hashing (SHA3-256/512, SHA-256, HMAC, PBKDF2, HKDF), AEAD ({@code AES-256-GCM},
 * {@code ChaCha20-Poly1305}), Signatures ({@code Ed25519}, Post-Quantum {@code ML-DSA}),
 * Key Exchange / KEM ({@code X25519}, Post-Quantum {@code ML-KEM}), {@code Password.hash},
 * CSPRNG ({@code Rand}), and constant-time {@code SecureCompare}.
 */
public class CryptoModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/crypto";

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft Crypto (JFlux)")
                .description("JFlux 1.2.1 cryptography: AES-GCM, ChaCha20-Poly1305, Ed25519, X25519, Post-Quantum ML-KEM & ML-DSA, HKDF, HMAC")
                .author("ExtendedWeb")
                .keyword("crypto")
                .keyword("jflux")
                .keyword("post-quantum")
                .build();
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new CryptoBridge());
    }

    public static final class CryptoBridge extends AloftPlatformBridge {
        @Override public String getCapabilityId() { return "crypto"; }
        @Override public String getAloftClassName() { return "Crypto"; }
        @Override public String getDescription() { return "JFlux 1.2.1 symmetric, asymmetric, hashing, and post-quantum cryptography"; }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("hash").param("algorithm", "string", false, "sha3-256, sha3-512, sha256, sha1", "sha3-256").param("text", "string", true, "Input text").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("hmac").param("algorithm", "string", false, "hmac-sha3-256, hmac-sha3-512", "hmac-sha3-256").param("key", "string", true, "Secret key").param("text", "string", true, "Message").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("randomHex").param("bytes", "number", false, "Byte count", 32).returns("string").async(false).build(),
                    AloftCapabilityAction.builder("hkdf").param("ikm", "string", true, "Input key material").param("salt", "string", false, "Salt").param("info", "string", false, "Context info").param("length", "number", false, "Derived bytes", 32).returns("string").async(false).build(),
                    AloftCapabilityAction.builder("aesGcmEncrypt").param("plaintext", "string", true, "Plaintext").param("keyHex", "string", true, "32-byte hex key").param("aad", "string", false, "Associated data").returns("object").async(false).build(),
                    AloftCapabilityAction.builder("aesGcmDecrypt").param("ciphertext", "string", true, "Base64 ciphertext").param("iv", "string", true, "Base64 12-byte IV").param("keyHex", "string", true, "32-byte hex key").param("aad", "string", false, "Associated data").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("chachaEncrypt").param("plaintext", "string", true, "Plaintext").param("keyHex", "string", true, "32-byte hex key").param("aad", "string", false, "Associated data").returns("object").async(false).build(),
                    AloftCapabilityAction.builder("chachaDecrypt").param("ciphertext", "string", true, "Base64 ciphertext").param("nonce", "string", true, "Base64 12-byte nonce").param("keyHex", "string", true, "32-byte hex key").param("aad", "string", false, "Associated data").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("ed25519KeyPair").returns("object").async(false).build(),
                    AloftCapabilityAction.builder("ed25519Sign").param("message", "string", true, "Message").param("privateKey", "string", true, "Base64 PKCS8 key").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("ed25519Verify").param("message", "string", true, "Message").param("signature", "string", true, "Base64 signature").param("publicKey", "string", true, "Base64 X509 key").returns("boolean").async(false).build(),
                    AloftCapabilityAction.builder("mlKemKeyPair").param("variant", "string", false, "ML-KEM-512, ML-KEM-768, ML-KEM-1024", "ML-KEM-768").returns("object").async(false).build(),
                    AloftCapabilityAction.builder("mlKemEncapsulate").param("publicKey", "string", true, "Base64 ML-KEM public key").param("variant", "string", false, "ML-KEM variant", "ML-KEM-768").returns("object").async(false).build(),
                    AloftCapabilityAction.builder("mlKemDecapsulate").param("encapsulation", "string", true, "Base64 encapsulation").param("privateKey", "string", true, "Base64 ML-KEM private key").param("variant", "string", false, "ML-KEM variant", "ML-KEM-768").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("passwordHash").param("password", "string", true, "Plaintext password").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("secureEquals").param("a", "string", true, "First string").param("b", "string", true, "Second string").returns("boolean").async(false).build()
            );
        }

        @Override
        public Object invokeAction(String action, Map<String, Object> params, AloftModuleContext context) throws Exception {
            Cryptography jf = Cryptography.defaults();
            return switch (action) {
                case "hash" -> {
                    String alg = String.valueOf(params.getOrDefault("algorithm", "sha3-256")).toLowerCase(Locale.ROOT);
                    byte[] data = String.valueOf(params.getOrDefault("text", "")).getBytes(StandardCharsets.UTF_8);
                    if ("sha256".equals(alg) || "sha-256".equals(alg)) {
                        yield Hex.encode(java.security.MessageDigest.getInstance("SHA-256").digest(data));
                    }
                    yield jf.hashHex(alg, data);
                }
                case "hmac" -> {
                    String alg = String.valueOf(params.getOrDefault("algorithm", "hmac-sha3-256")).toLowerCase(Locale.ROOT);
                    byte[] key = String.valueOf(params.getOrDefault("key", "")).getBytes(StandardCharsets.UTF_8);
                    byte[] data = String.valueOf(params.getOrDefault("text", "")).getBytes(StandardCharsets.UTF_8);
                    yield jf.hmacHex(alg, key, data);
                }
                case "randomHex" -> {
                    int n = params.get("bytes") instanceof Number num ? num.intValue() : 32;
                    yield Hex.encode(Rand.secure(Math.max(1, Math.min(n, 4096))));
                }
                case "hkdf" -> {
                    byte[] ikm = String.valueOf(params.getOrDefault("ikm", "")).getBytes(StandardCharsets.UTF_8);
                    byte[] salt = String.valueOf(params.getOrDefault("salt", "")).getBytes(StandardCharsets.UTF_8);
                    byte[] info = String.valueOf(params.getOrDefault("info", "")).getBytes(StandardCharsets.UTF_8);
                    int len = params.get("length") instanceof Number num ? num.intValue() : 32;
                    yield Hex.encode(HKDF.deriveKey(ikm, salt, info, len));
                }
                case "aesGcmEncrypt" -> {
                    byte[] pt = String.valueOf(params.getOrDefault("plaintext", "")).getBytes(StandardCharsets.UTF_8);
                    byte[] key = Hex.decode(String.valueOf(params.get("keyHex")));
                    byte[] iv = Rand.secure(12);
                    byte[] aad = params.get("aad") != null ? String.valueOf(params.get("aad")).getBytes(StandardCharsets.UTF_8) : null;
                    byte[] ct = AES.gcm(pt, key, iv, aad, true);
                    yield Map.of("iv", Base64.getEncoder().encodeToString(iv), "ciphertext", Base64.getEncoder().encodeToString(ct));
                }
                case "aesGcmDecrypt" -> {
                    byte[] ct = Base64.getDecoder().decode(String.valueOf(params.get("ciphertext")));
                    byte[] iv = Base64.getDecoder().decode(String.valueOf(params.get("iv")));
                    byte[] key = Hex.decode(String.valueOf(params.get("keyHex")));
                    byte[] aad = params.get("aad") != null ? String.valueOf(params.get("aad")).getBytes(StandardCharsets.UTF_8) : null;
                    yield new String(AES.gcm(ct, key, iv, aad, false), StandardCharsets.UTF_8);
                }
                case "chachaEncrypt" -> {
                    byte[] pt = String.valueOf(params.getOrDefault("plaintext", "")).getBytes(StandardCharsets.UTF_8);
                    byte[] key = Hex.decode(String.valueOf(params.get("keyHex")));
                    byte[] nonce = ChaCha20Poly1305.generateNonce();
                    byte[] aad = params.get("aad") != null ? String.valueOf(params.get("aad")).getBytes(StandardCharsets.UTF_8) : null;
                    byte[] ct = ChaCha20Poly1305.encrypt(pt, key, nonce, aad);
                    yield Map.of("nonce", Base64.getEncoder().encodeToString(nonce), "ciphertext", Base64.getEncoder().encodeToString(ct));
                }
                case "chachaDecrypt" -> {
                    byte[] ct = Base64.getDecoder().decode(String.valueOf(params.get("ciphertext")));
                    byte[] nonce = Base64.getDecoder().decode(String.valueOf(params.get("nonce")));
                    byte[] key = Hex.decode(String.valueOf(params.get("keyHex")));
                    byte[] aad = params.get("aad") != null ? String.valueOf(params.get("aad")).getBytes(StandardCharsets.UTF_8) : null;
                    yield new String(ChaCha20Poly1305.decrypt(ct, key, nonce, aad), StandardCharsets.UTF_8);
                }
                case "ed25519KeyPair" -> {
                    KeyPair kp = Ed25519.generateKeyPair();
                    yield Map.of(
                            "publicKey", Base64.getEncoder().encodeToString(kp.getPublic().getEncoded()),
                            "privateKey", Base64.getEncoder().encodeToString(kp.getPrivate().getEncoded())
                    );
                }
                case "ed25519Sign" -> {
                    byte[] msg = String.valueOf(params.getOrDefault("message", "")).getBytes(StandardCharsets.UTF_8);
                    byte[] priv = Base64.getDecoder().decode(String.valueOf(params.get("privateKey")));
                    byte[] sig = Ed25519.sign(msg, Ed25519.privateKeyFromBytes(priv));
                    yield Base64.getEncoder().encodeToString(sig);
                }
                case "ed25519Verify" -> {
                    byte[] msg = String.valueOf(params.getOrDefault("message", "")).getBytes(StandardCharsets.UTF_8);
                    byte[] sig = Base64.getDecoder().decode(String.valueOf(params.get("signature")));
                    byte[] pub = Base64.getDecoder().decode(String.valueOf(params.get("publicKey")));
                    yield Ed25519.verify(msg, sig, Ed25519.publicKeyFromBytes(pub));
                }
                case "mlKemKeyPair" -> {
                    String variant = String.valueOf(params.getOrDefault("variant", "ML-KEM-768"));
                    byte[][] pair = MLKEM.generateKeyPair(variant);
                    yield Map.of(
                            "variant", variant,
                            "publicKey", Base64.getEncoder().encodeToString(pair[0]),
                            "privateKey", Base64.getEncoder().encodeToString(pair[1])
                    );
                }
                case "mlKemEncapsulate" -> {
                    String variant = String.valueOf(params.getOrDefault("variant", "ML-KEM-768"));
                    byte[] pub = Base64.getDecoder().decode(String.valueOf(params.get("publicKey")));
                    try (EncapsulatedSecret es = MLKEM.encapsulate(pub, variant)) {
                        yield Map.of(
                                "variant", variant,
                                "encapsulation", Base64.getEncoder().encodeToString(es.encapsulation()),
                                "secretHex", Hex.encode(es.secret())
                        );
                    }
                }
                case "mlKemDecapsulate" -> {
                    String variant = String.valueOf(params.getOrDefault("variant", "ML-KEM-768"));
                    byte[] enc = Base64.getDecoder().decode(String.valueOf(params.get("encapsulation")));
                    byte[] priv = Base64.getDecoder().decode(String.valueOf(params.get("privateKey")));
                    yield Hex.encode(MLKEM.decapsulate(enc, priv, variant));
                }
                case "passwordHash" -> Password.hash(String.valueOf(params.getOrDefault("password", "")));
                case "secureEquals" -> SecureCompare.equals(String.valueOf(params.getOrDefault("a", "")), String.valueOf(params.getOrDefault("b", "")));
                default -> throw new UnsupportedOperationException("Unknown crypto action: " + action);
            };
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("typeof crypto !== 'undefined' && !!crypto.subtle")
                    .js("""
                          return {
                            sha256: async function (p) {
                              var data = new TextEncoder().encode(String((p && p.text) || ''));
                              var dig = await crypto.subtle.digest('SHA-256', data);
                              return Array.from(new Uint8Array(dig)).map(function (b) { return b.toString(16).padStart(2, '0'); }).join('');
                            },
                            randomHex: function (p) {
                              var n = (p && p.bytes) ? Number(p.bytes) : 32;
                              var arr = crypto.getRandomValues(new Uint8Array(n));
                              return Array.from(arr).map(function (b) { return b.toString(16).padStart(2, '0'); }).join('');
                            }
                          };
                        """)
                    .build();
        }
    }
}
