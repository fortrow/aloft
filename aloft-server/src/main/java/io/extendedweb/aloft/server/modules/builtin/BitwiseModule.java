package io.extendedweb.aloft.server.modules.builtin;

import io.extendedweb.aloft.lib.modules.*;

import java.util.List;
import java.util.Map;

/**
 * First-party Functional Bitwise Operations module ({@code @extendedweb/bitwise}) exposing
 * bitwise arithmetic, bit rotations, bitmask flags, popcount, leading/trailing zeros, and
 * binary formatting as clean `.aloft` functions ({@code Bitwise.and(...)}, {@code Bitwise.setBit(...)}, etc.).
 */
public class BitwiseModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/bitwise";

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft Bitwise")
                .description("Bitwise operations as functions: and, or, xor, not, shifts, rotations, bitmasks, popcount")
                .author("ExtendedWeb")
                .keyword("bitwise")
                .keyword("math")
                .keyword("flags")
                .build();
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new BitwiseBridge());
    }

    private static long toLong(Object v) {
        if (v == null) return 0L;
        if (v instanceof Number n) return n.longValue();
        String s = v.toString().trim();
        if (s.startsWith("0x") || s.startsWith("0X")) return Long.parseUnsignedLong(s.substring(2), 16);
        if (s.startsWith("0b") || s.startsWith("0B")) return Long.parseUnsignedLong(s.substring(2), 2);
        return Long.parseLong(s);
    }

    public static final class BitwiseBridge extends AloftPlatformBridge {
        @Override public String getCapabilityId() { return "bitwise"; }
        @Override public String getAloftClassName() { return "Bitwise"; }
        @Override public String getDescription() { return "64-bit / 32-bit functional bitwise operators and bitmask helpers"; }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("and").param("a", "number", true, "Left operand").param("b", "number", true, "Right operand").returns("number").async(false).build(),
                    AloftCapabilityAction.builder("or").param("a", "number", true, "Left operand").param("b", "number", true, "Right operand").returns("number").async(false).build(),
                    AloftCapabilityAction.builder("xor").param("a", "number", true, "Left operand").param("b", "number", true, "Right operand").returns("number").async(false).build(),
                    AloftCapabilityAction.builder("not").param("a", "number", true, "Operand").returns("number").async(false).build(),
                    AloftCapabilityAction.builder("shl").param("a", "number", true, "Value").param("bits", "number", true, "Shift count").returns("number").async(false).build(),
                    AloftCapabilityAction.builder("shr").param("a", "number", true, "Value").param("bits", "number", true, "Arithmetic right shift count").returns("number").async(false).build(),
                    AloftCapabilityAction.builder("ushr").param("a", "number", true, "Value").param("bits", "number", true, "Unsigned right shift count").returns("number").async(false).build(),
                    AloftCapabilityAction.builder("rotl32").param("a", "number", true, "32-bit value").param("bits", "number", true, "Rotate count").returns("number").async(false).build(),
                    AloftCapabilityAction.builder("rotr32").param("a", "number", true, "32-bit value").param("bits", "number", true, "Rotate count").returns("number").async(false).build(),
                    AloftCapabilityAction.builder("popcount").param("a", "number", true, "Value").returns("number").async(false).build(),
                    AloftCapabilityAction.builder("clz32").param("a", "number", true, "32-bit value").returns("number").async(false).build(),
                    AloftCapabilityAction.builder("ctz32").param("a", "number", true, "32-bit value").returns("number").async(false).build(),
                    AloftCapabilityAction.builder("hasBit").param("value", "number", true, "Bitfield").param("bit", "number", true, "0-based bit index").returns("boolean").async(false).build(),
                    AloftCapabilityAction.builder("setBit").param("value", "number", true, "Bitfield").param("bit", "number", true, "0-based bit index").returns("number").async(false).build(),
                    AloftCapabilityAction.builder("clearBit").param("value", "number", true, "Bitfield").param("bit", "number", true, "0-based bit index").returns("number").async(false).build(),
                    AloftCapabilityAction.builder("toggleBit").param("value", "number", true, "Bitfield").param("bit", "number", true, "0-based bit index").returns("number").async(false).build(),
                    AloftCapabilityAction.builder("hasFlag").param("mask", "number", true, "Bitmask").param("flag", "number", true, "Flag bits").returns("boolean").async(false).build(),
                    AloftCapabilityAction.builder("toBinary").param("value", "number", true, "Value").param("width", "number", false, "Min binary digits", 8).returns("string").async(false).build(),
                    AloftCapabilityAction.builder("fromBinary").param("binary", "string", true, "Binary string").returns("number").async(false).build()
            );
        }

        @Override
        public Object invokeAction(String action, Map<String, Object> params, AloftModuleContext context) {
            return switch (action) {
                case "and" -> toLong(params.get("a")) & toLong(params.get("b"));
                case "or" -> toLong(params.get("a")) | toLong(params.get("b"));
                case "xor" -> toLong(params.get("a")) ^ toLong(params.get("b"));
                case "not" -> ~toLong(params.get("a"));
                case "shl" -> toLong(params.get("a")) << (int) toLong(params.get("bits"));
                case "shr" -> toLong(params.get("a")) >> (int) toLong(params.get("bits"));
                case "ushr" -> toLong(params.get("a")) >>> (int) toLong(params.get("bits"));
                case "rotl32" -> Integer.rotateLeft((int) toLong(params.get("a")), (int) toLong(params.get("bits"))) & 0xFFFFFFFFL;
                case "rotr32" -> Integer.rotateRight((int) toLong(params.get("a")), (int) toLong(params.get("bits"))) & 0xFFFFFFFFL;
                case "popcount" -> Long.bitCount(toLong(params.get("a")));
                case "clz32" -> Integer.numberOfLeadingZeros((int) toLong(params.get("a")));
                case "ctz32" -> Integer.numberOfTrailingZeros((int) toLong(params.get("a")));
                case "hasBit" -> ((toLong(params.get("value")) >>> (int) toLong(params.get("bit"))) & 1L) != 0L;
                case "setBit" -> toLong(params.get("value")) | (1L << (int) toLong(params.get("bit")));
                case "clearBit" -> toLong(params.get("value")) & ~(1L << (int) toLong(params.get("bit")));
                case "toggleBit" -> toLong(params.get("value")) ^ (1L << (int) toLong(params.get("bit")));
                case "hasFlag" -> {
                    long f = toLong(params.get("flag"));
                    yield (toLong(params.get("mask")) & f) == f;
                }
                case "toBinary" -> {
                    int w = params.get("width") != null ? (int) toLong(params.get("width")) : 8;
                    String bin = Long.toBinaryString(toLong(params.get("value")));
                    yield bin.length() >= w ? bin : "0".repeat(w - bin.length()) + bin;
                }
                case "fromBinary" -> Long.parseUnsignedLong(String.valueOf(params.getOrDefault("binary", "0")).trim().replaceFirst("^0[bB]", ""), 2);
                default -> throw new UnsupportedOperationException("Unknown bitwise action: " + action);
            };
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("true")
                    .js("""
                          return {
                            and: function (p) { return (p.a | 0) & (p.b | 0); },
                            or: function (p) { return (p.a | 0) | (p.b | 0); },
                            xor: function (p) { return (p.a | 0) ^ (p.b | 0); },
                            not: function (p) { return ~(p.a | 0); },
                            shl: function (p) { return (p.a | 0) << (p.bits | 0); },
                            shr: function (p) { return (p.a | 0) >> (p.bits | 0); },
                            ushr: function (p) { return (p.a >>> (p.bits | 0)); },
                            hasBit: function (p) { return (((p.value | 0) >>> (p.bit | 0)) & 1) !== 0; },
                            setBit: function (p) { return (p.value | 0) | (1 << (p.bit | 0)); },
                            clearBit: function (p) { return (p.value | 0) & ~(1 << (p.bit | 0)); },
                            toggleBit: function (p) { return (p.value | 0) ^ (1 << (p.bit | 0)); },
                            hasFlag: function (p) { return ((p.mask | 0) & (p.flag | 0)) === (p.flag | 0); },
                            clz32: function (p) { return Math.clz32(p.a | 0); }
                          };
                        """)
                    .build();
        }
    }
}
