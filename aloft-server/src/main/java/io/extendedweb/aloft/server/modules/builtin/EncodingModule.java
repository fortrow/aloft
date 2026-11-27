package io.extendedweb.aloft.server.modules.builtin;

import com.fortrow.jflux.encoding.BaseX;
import com.fortrow.jflux.encoding.Hex;
import io.extendedweb.aloft.lib.modules.*;

import java.math.BigInteger;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * First-party Multi-Format Encoding module ({@code @extendedweb/encoding}) backed by JFlux
 * {@link BaseX} &amp; {@link Hex} plus Base64URL, Base58 (Bitcoin), Base32 (RFC 4648), URL, and HTML codecs.
 */
public class EncodingModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/encoding";
    private static final String BASE58_ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz";
    private static final String BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft Encoding")
                .description("Base64, Base64URL, Base58, Base32, Hex (JFlux), URL, and HTML encoding/decoding")
                .author("ExtendedWeb")
                .keyword("encoding")
                .keyword("base64")
                .keyword("base58")
                .keyword("hex")
                .build();
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new EncodingBridge());
    }

    public static String encodeBase58(byte[] input) {
        if (input == null || input.length == 0) return "";
        int zeros = 0;
        while (zeros < input.length && input[zeros] == 0) zeros++;
        BigInteger value = new BigInteger(1, input);
        BigInteger base = BigInteger.valueOf(58);
        StringBuilder sb = new StringBuilder();
        while (value.compareTo(BigInteger.ZERO) > 0) {
            BigInteger[] qr = value.divideAndRemainder(base);
            sb.append(BASE58_ALPHABET.charAt(qr[1].intValue()));
            value = qr[0];
        }
        for (int i = 0; i < zeros; i++) sb.append('1');
        return sb.reverse().toString();
    }

    public static byte[] decodeBase58(String input) {
        if (input == null || input.isEmpty()) return new byte[0];
        int zeros = 0;
        while (zeros < input.length() && input.charAt(zeros) == '1') zeros++;
        BigInteger value = BigInteger.ZERO;
        BigInteger base = BigInteger.valueOf(58);
        for (int i = zeros; i < input.length(); i++) {
            int digit = BASE58_ALPHABET.indexOf(input.charAt(i));
            if (digit < 0) throw new IllegalArgumentException("Invalid Base58 character: " + input.charAt(i));
            value = value.multiply(base).add(BigInteger.valueOf(digit));
        }
        byte[] raw = value.equals(BigInteger.ZERO) ? new byte[0] : value.toByteArray();
        int stripSign = (raw.length > 0 && raw[0] == 0) ? 1 : 0;
        byte[] out = new byte[zeros + (raw.length - stripSign)];
        System.arraycopy(raw, stripSign, out, zeros, raw.length - stripSign);
        return out;
    }

    public static String encodeBase32(byte[] data) {
        if (data == null || data.length == 0) return "";
        StringBuilder out = new StringBuilder((data.length * 8 + 4) / 5);
        int buffer = 0;
        int bitsLeft = 0;
        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xFF);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                bitsLeft -= 5;
                out.append(BASE32_ALPHABET.charAt((buffer >> bitsLeft) & 0x1F));
            }
        }
        if (bitsLeft > 0) {
            out.append(BASE32_ALPHABET.charAt((buffer << (5 - bitsLeft)) & 0x1F));
        }
        while (out.length() % 8 != 0) out.append('=');
        return out.toString();
    }

    public static byte[] decodeBase32(String input) {
        if (input == null || input.isBlank()) return new byte[0];
        String clean = input.trim().toUpperCase(Locale.ROOT).replace("=", "").replaceAll("\\s+", "");
        byte[] out = new byte[(clean.length() * 5) / 8];
        int buffer = 0, bitsLeft = 0, idx = 0;
        for (int i = 0; i < clean.length(); i++) {
            int val = BASE32_ALPHABET.indexOf(clean.charAt(i));
            if (val < 0) throw new IllegalArgumentException("Invalid Base32 char: " + clean.charAt(i));
            buffer = (buffer << 5) | val;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                bitsLeft -= 8;
                out[idx++] = (byte) ((buffer >> bitsLeft) & 0xFF);
            }
        }
        return idx == out.length ? out : Arrays.copyOf(out, idx);
    }

    public static final class EncodingBridge extends AloftPlatformBridge {
        @Override public String getCapabilityId() { return "encoding"; }
        @Override public String getAloftClassName() { return "Encoding"; }
        @Override public String getDescription() { return "Base64, Base64URL, Base58, Base32, Hex, URL, and HTML codecs"; }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("base64Encode").param("text", "string", true, "Input text").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("base64Decode").param("text", "string", true, "Base64 string").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("base64UrlEncode").param("text", "string", true, "Input text").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("base64UrlDecode").param("text", "string", true, "Base64URL string").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("base58Encode").param("text", "string", true, "Input text").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("base58Decode").param("text", "string", true, "Base58 string").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("base32Encode").param("text", "string", true, "Input text").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("base32Decode").param("text", "string", true, "Base32 string").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("hexEncode").param("text", "string", true, "Input text").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("hexDecode").param("text", "string", true, "Hex string").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("urlEncode").param("text", "string", true, "Input text").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("urlDecode").param("text", "string", true, "URL-encoded string").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("htmlEscape").param("text", "string", true, "Input text").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("htmlUnescape").param("text", "string", true, "Escaped HTML").returns("string").async(false).build()
            );
        }

        @Override
        public Object invokeAction(String action, Map<String, Object> params, AloftModuleContext context) {
            String text = params != null && params.get("text") != null ? String.valueOf(params.get("text")) : "";
            return switch (action) {
                case "base64Encode" -> BaseX.encode64(text);
                case "base64Decode" -> BaseX.stringFrom64(text);
                case "base64UrlEncode" -> Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
                case "base64UrlDecode" -> new String(Base64.getUrlDecoder().decode(text), StandardCharsets.UTF_8);
                case "base58Encode" -> encodeBase58(text.getBytes(StandardCharsets.UTF_8));
                case "base58Decode" -> new String(decodeBase58(text), StandardCharsets.UTF_8);
                case "base32Encode" -> encodeBase32(text.getBytes(StandardCharsets.UTF_8));
                case "base32Decode" -> new String(decodeBase32(text), StandardCharsets.UTF_8);
                case "hexEncode" -> Hex.encode(text.getBytes(StandardCharsets.UTF_8));
                case "hexDecode" -> new String(Hex.decode(text), StandardCharsets.UTF_8);
                case "urlEncode" -> URLEncoder.encode(text, StandardCharsets.UTF_8);
                case "urlDecode" -> URLDecoder.decode(text, StandardCharsets.UTF_8);
                case "htmlEscape" -> text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
                case "htmlUnescape" -> text.replace("&#39;", "'").replace("&quot;", "\"").replace("&gt;", ">").replace("&lt;", "<").replace("&amp;", "&");
                default -> throw new UnsupportedOperationException("Unknown encoding action: " + action);
            };
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("typeof TextEncoder !== 'undefined'")
                    .js("""
                          var B58 = '123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz';
                          function toBytes(s) { return new TextEncoder().encode(String(s || '')); }
                          function fromBytes(b) { return new TextDecoder().decode(b); }
                          return {
                            base64Encode: function (p) { var b = toBytes(p && p.text), s = ''; b.forEach(function (x) { s += String.fromCharCode(x); }); return btoa(s); },
                            base64Decode: function (p) { var s = atob(String((p && p.text) || '')), b = new Uint8Array(s.length); for (var i = 0; i < s.length; i++) b[i] = s.charCodeAt(i); return fromBytes(b); },
                            hexEncode: function (p) { return Array.from(toBytes(p && p.text)).map(function (b) { return b.toString(16).padStart(2, '0'); }).join(''); },
                            hexDecode: function (p) { var h = String((p && p.text) || '').replace(/\\s+/g, ''); var b = new Uint8Array(h.length / 2); for (var i = 0; i < b.length; i++) b[i] = parseInt(h.substr(i * 2, 2), 16); return fromBytes(b); },
                            urlEncode: function (p) { return encodeURIComponent(String((p && p.text) || '')); },
                            urlDecode: function (p) { return decodeURIComponent(String((p && p.text) || '')); },
                            base58Encode: function (p) {
                              var bytes = toBytes(p && p.text), digits = [0];
                              for (var i = 0; i < bytes.length; i++) {
                                var carry = bytes[i];
                                for (var j = 0; j < digits.length; j++) { carry += digits[j] << 8; digits[j] = carry % 58; carry = (carry / 58) | 0; }
                                while (carry > 0) { digits.push(carry % 58); carry = (carry / 58) | 0; }
                              }
                              var out = '';
                              for (var k = 0; k < bytes.length && bytes[k] === 0; k++) out += '1';
                              for (var m = digits.length - 1; m >= 0; m--) out += B58[digits[m]];
                              return out;
                            }
                          };
                        """)
                    .build();
        }
    }
}
