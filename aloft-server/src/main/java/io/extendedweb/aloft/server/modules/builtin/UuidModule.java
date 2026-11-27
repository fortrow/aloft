package io.extendedweb.aloft.server.modules.builtin;

import com.fortrow.jflux.crypto.Rand;
import com.fortrow.jflux.crypto.builtin.A32;
import com.fortrow.jflux.crypto.builtin.ID;
import io.extendedweb.aloft.lib.modules.*;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/**
 * First-party UUID &amp; Identifier module ({@code @extendedweb/uuid}) supporting UUID v4,
 * time-ordered RFC 9562 UUID v7, deterministic UUID v5, JFlux {@link ID} / {@link A32} short IDs,
 * validation, and v7 timestamp extraction.
 */
public class UuidModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/uuid";
    public static final UUID NAMESPACE_DNS = UUID.fromString("6ba7b810-9dad-11d1-80b4-00c04fd430c8");
    public static final UUID NAMESPACE_URL = UUID.fromString("6ba7b811-9dad-11d1-80b4-00c04fd430c8");

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft UUID")
                .description("UUID v4, RFC 9562 time-ordered UUID v7, deterministic UUID v5, and JFlux compact IDs")
                .author("ExtendedWeb")
                .keyword("uuid")
                .keyword("uuidv7")
                .keyword("id")
                .build();
    }

    /** Generates an RFC 9562 time-ordered UUID v7 using JFlux CSPRNG. */
    public static UUID generateV7() {
        long ms = System.currentTimeMillis();
        byte[] rand = Rand.secure(10);
        long msb = ((ms & 0xFFFFFFFFFFFFL) << 16)
                | 0x7000L
                | (((rand[0] & 0x0FL) << 8) | (rand[1] & 0xFFL));
        long lsb = ((rand[2] & 0x3FL) | 0x80L) << 56;
        for (int i = 3; i < 10; i++) {
            lsb |= (rand[i] & 0xFFL) << (8 * (9 - i));
        }
        return new UUID(msb, lsb);
    }

    /** Generates a deterministic RFC 4122 UUID v5 (SHA-1). */
    public static UUID generateV5(UUID namespace, String name) {
        try {
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            ByteBuffer nsBuf = ByteBuffer.allocate(16);
            nsBuf.putLong(namespace.getMostSignificantBits());
            nsBuf.putLong(namespace.getLeastSignificantBits());
            sha1.update(nsBuf.array());
            sha1.update((name == null ? "" : name).getBytes(StandardCharsets.UTF_8));
            byte[] hash = sha1.digest();
            hash[6] = (byte) ((hash[6] & 0x0F) | 0x50); // version 5
            hash[8] = (byte) ((hash[8] & 0x3F) | 0x80); // variant IETF
            ByteBuffer out = ByteBuffer.wrap(hash, 0, 16);
            return new UUID(out.getLong(), out.getLong());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static long extractV7TimestampMs(UUID uuid) {
        if (uuid == null || uuid.version() != 7) throw new IllegalArgumentException("Not a UUID v7");
        return uuid.getMostSignificantBits() >>> 16;
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new UuidBridge());
    }

    public static final class UuidBridge extends AloftPlatformBridge {
        @Override public String getCapabilityId() { return "uuid"; }
        @Override public String getAloftClassName() { return "Uuid"; }
        @Override public String getDescription() { return "UUID v4, time-ordered UUID v7, deterministic UUID v5, and compact IDs"; }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("v4").description("Generate a random UUID v4").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("v7").description("Generate an RFC 9562 time-ordered UUID v7").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("v5").description("Generate a deterministic UUID v5").param("name", "string", true, "Input name").param("namespace", "string", false, "Namespace UUID or 'dns'/'url'", "url").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("shortId").description("Generate a compact JFlux ID").param("seed", "string", false, "Optional seed for A32").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("isValid").param("value", "string", true, "Candidate UUID string").returns("boolean").async(false).build(),
                    AloftCapabilityAction.builder("version").param("value", "string", true, "UUID string").returns("number").async(false).build(),
                    AloftCapabilityAction.builder("timestamp").description("Extract Unix ms timestamp from a UUID v7").param("value", "string", true, "UUID v7 string").returns("number").async(false).build()
            );
        }

        @Override
        public Object invokeAction(String action, Map<String, Object> params, AloftModuleContext context) {
            return switch (action) {
                case "v4" -> UUID.randomUUID().toString();
                case "v7" -> generateV7().toString();
                case "v5" -> {
                    String nsRaw = String.valueOf(params.getOrDefault("namespace", "url")).trim();
                    UUID ns = "dns".equalsIgnoreCase(nsRaw) ? NAMESPACE_DNS
                            : ("url".equalsIgnoreCase(nsRaw) ? NAMESPACE_URL : UUID.fromString(nsRaw));
                    yield generateV5(ns, String.valueOf(params.getOrDefault("name", ""))).toString();
                }
                case "shortId" -> params != null && params.get("seed") != null
                        ? A32.get(String.valueOf(params.get("seed")))
                        : ID.get();
                case "isValid" -> {
                    try { UUID.fromString(String.valueOf(params.getOrDefault("value", "")).trim()); yield true; }
                    catch (Exception e) { yield false; }
                }
                case "version" -> UUID.fromString(String.valueOf(params.get("value")).trim()).version();
                case "timestamp" -> extractV7TimestampMs(UUID.fromString(String.valueOf(params.get("value")).trim()));
                default -> throw new UnsupportedOperationException("Unknown uuid action: " + action);
            };
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("typeof crypto !== 'undefined'")
                    .js("""
                          return {
                            v4: function () {
                              if (crypto.randomUUID) return crypto.randomUUID();
                              var b = crypto.getRandomValues(new Uint8Array(16));
                              b[6] = (b[6] & 0x0f) | 0x40; b[8] = (b[8] & 0x3f) | 0x80;
                              var h = Array.from(b).map(function (x) { return x.toString(16).padStart(2, '0'); }).join('');
                              return h.slice(0,8)+'-'+h.slice(8,12)+'-'+h.slice(12,16)+'-'+h.slice(16,20)+'-'+h.slice(20);
                            },
                            v7: function () {
                              var ms = Date.now();
                              var b = crypto.getRandomValues(new Uint8Array(16));
                              b[0] = (ms / 0x10000000000) & 0xff; b[1] = (ms / 0x100000000) & 0xff;
                              b[2] = (ms / 0x1000000) & 0xff; b[3] = (ms / 0x10000) & 0xff;
                              b[4] = (ms / 0x100) & 0xff; b[5] = ms & 0xff;
                              b[6] = (b[6] & 0x0f) | 0x70; b[8] = (b[8] & 0x3f) | 0x80;
                              var h = Array.from(b).map(function (x) { return x.toString(16).padStart(2, '0'); }).join('');
                              return h.slice(0,8)+'-'+h.slice(8,12)+'-'+h.slice(12,16)+'-'+h.slice(16,20)+'-'+h.slice(20);
                            },
                            isValid: function (p) { return /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(String((p && p.value) || '')); }
                          };
                        """)
                    .build();
        }
    }
}
