package io.extendedweb.aloft.server.modules;

import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.lib.modules.AloftModuleClass;
import io.extendedweb.aloft.lib.modules.AloftModuleRegistry;
import io.extendedweb.aloft.server.base.http.debug.DebugServer;
import io.extendedweb.aloft.server.compiler.compile.base.AloftCompiler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end verification of all 9 built-in standard library modules:
 * {@code @extendedweb/intl}, {@code @extendedweb/encoding}, {@code @extendedweb/crypto} (JFlux),
 * {@code @extendedweb/uuid}, {@code @extendedweb/pdf}, {@code @extendedweb/xml},
 * {@code @extendedweb/bitwise}, {@code @extendedweb/csv} (JFlux), and {@code @extendedweb/shell}.
 */
class StdLibModulesTest {

    @Test
    @SuppressWarnings("unchecked")
    void allNineStandardLibraryModulesWorkEndToEnd(@TempDir Path tempDir) throws Exception {
        Path appDir = tempDir.resolve("stdlib-app");
        Files.createDirectories(appDir.resolve("src"));

        Files.writeString(appDir.resolve("settings.json"), """
                {
                  "project": {
                    "name": "StdLibDemo",
                    "package": "io.extendedweb.stdlibdemo",
                    "project-file": "src/Project.aloft",
                    "version": "1.0.0"
                  },
                  "modules": {
                    "@extendedweb/shell": {
                      "config": {
                        "allowedCommands": ["echo", "uname"]
                      }
                    }
                  }
                }
                """);

        Files.writeString(appDir.resolve("src/Project.aloft"), """
                theme StdTheme { primary: '#2563eb' }

                component StdHome {
                    b58 string = ''
                    mask int = 0
                    greeting string = ''
                    shellOut string = ''

                    mount: Container(children: [
                        Header(text: 'Aloft Standard Modules')
                    ])

                    update runChecks() {
                        this.b58 = Encoding.base58Encode({ text: 'Aloft' });
                        this.mask = Bitwise.setBit({ value: 1, bit: 3 });
                        Intl.loadCatalog({ locale: 'ar-SA', entries: { welcome: 'مرحبا {name}' } });
                        this.greeting = Intl.t({ locale: 'ar-SA', key: 'welcome', params: { name: 'Aloft' } });
                        sh = Shell.exec({ command: 'echo', args: ['aloft-shell-ok'] });
                        this.shellOut = sh.stdout;
                    }
                }

                ::page HomePage {
                    title: 'StdLib'
                    child: StdHome()
                }

                ::routes default {
                    HomePage: /
                }

                ::project StdLibDemo {
                    theme: StdTheme
                    routes: [ default ]
                }
                """);

        AppConfig cfg = new AppConfig(appDir.resolve("settings.json").toString());
        AloftCompiler compiler = new AloftCompiler(cfg, false);
        assertFalse(compiler.hasErrors(), () -> "Compiler errors: " + compiler.getErrors());
        AloftModuleRegistry reg = compiler.getModuleRegistry();

        // 1. @extendedweb/intl (translations, RTL/LTR bidi, plural, currency)
        AloftModuleClass intl = reg.findClass("Intl").orElseThrow();
        assertEquals("rtl", intl.invoke("direction", Map.of("locale", "ar-SA")));
        assertEquals("ltr", intl.invoke("direction", Map.of("locale", "en-US")));
        assertEquals(true, intl.invoke("isRtl", Map.of("locale", "he-IL")));
        String wrapped = String.valueOf(intl.invoke("wrapBidi", Map.of("text", "שלום", "locale", "he-IL")));
        assertTrue(wrapped.startsWith("\u2067") && wrapped.endsWith("\u2069"));
        assertEquals("שלום", intl.invoke("stripBidi", Map.of("text", wrapped)));
        assertEquals("1 item", intl.invoke("plural", Map.of("count", 1, "one", "{count} item", "other", "{count} items")));
        assertEquals("5 items", intl.invoke("plural", Map.of("count", 5, "one", "{count} item", "other", "{count} items")));
        assertTrue(String.valueOf(intl.invoke("formatCurrency", Map.of("value", 42.5, "currency", "USD", "locale", "en-US"))).contains("42.50"));

        // 2. @extendedweb/encoding (Base64, Base64URL, Base58, Base32, Hex, URL, HTML)
        AloftModuleClass enc = reg.findClass("Encoding").orElseThrow();
        String b64 = String.valueOf(enc.invoke("base64Encode", Map.of("text", "Aloft 2026")));
        assertEquals("Aloft 2026", enc.invoke("base64Decode", Map.of("text", b64)));
        String b58 = String.valueOf(enc.invoke("base58Encode", Map.of("text", "Hello Base58!")));
        assertEquals("Hello Base58!", enc.invoke("base58Decode", Map.of("text", b58)));
        String b32 = String.valueOf(enc.invoke("base32Encode", Map.of("text", "Aloft")));
        assertEquals("Aloft", enc.invoke("base32Decode", Map.of("text", b32)));
        String hex = String.valueOf(enc.invoke("hexEncode", Map.of("text", "ABC")));
        assertEquals("414243", hex.toLowerCase());
        assertEquals("ABC", enc.invoke("hexDecode", Map.of("text", hex)));
        assertEquals("&lt;b&gt;", enc.invoke("htmlEscape", Map.of("text", "<b>")));

        // 3. @extendedweb/crypto (JFlux AES-GCM, ChaCha20-Poly1305, Ed25519, Post-Quantum ML-KEM-768, HKDF, Password)
        AloftModuleClass crypto = reg.findClass("Crypto").orElseThrow();
        String keyHex = String.valueOf(crypto.invoke("randomHex", Map.of("bytes", 32)));
        assertEquals(64, keyHex.length());
        Map<String, Object> aesEnc = (Map<String, Object>) crypto.invoke("aesGcmEncrypt", Map.of("plaintext", "jflux-aes-ok", "keyHex", keyHex, "aad", "hdr"));
        assertEquals("jflux-aes-ok", crypto.invoke("aesGcmDecrypt", Map.of("ciphertext", aesEnc.get("ciphertext"), "iv", aesEnc.get("iv"), "keyHex", keyHex, "aad", "hdr")));

        Map<String, Object> ccEnc = (Map<String, Object>) crypto.invoke("chachaEncrypt", Map.of("plaintext", "jflux-chacha-ok", "keyHex", keyHex));
        assertEquals("jflux-chacha-ok", crypto.invoke("chachaDecrypt", Map.of("ciphertext", ccEnc.get("ciphertext"), "nonce", ccEnc.get("nonce"), "keyHex", keyHex)));

        Map<String, Object> edKp = (Map<String, Object>) crypto.invoke("ed25519KeyPair");
        String edSig = String.valueOf(crypto.invoke("ed25519Sign", Map.of("message", "sign-me", "privateKey", edKp.get("privateKey"))));
        assertEquals(true, crypto.invoke("ed25519Verify", Map.of("message", "sign-me", "signature", edSig, "publicKey", edKp.get("publicKey"))));

        Map<String, Object> kemKp = (Map<String, Object>) crypto.invoke("mlKemKeyPair", Map.of("variant", "ML-KEM-768"));
        Map<String, Object> kemEnc = (Map<String, Object>) crypto.invoke("mlKemEncapsulate", Map.of("publicKey", kemKp.get("publicKey"), "variant", "ML-KEM-768"));
        Object kemDec = crypto.invoke("mlKemDecapsulate", Map.of("encapsulation", kemEnc.get("encapsulation"), "privateKey", kemKp.get("privateKey"), "variant", "ML-KEM-768"));
        assertEquals(kemEnc.get("secretHex"), kemDec);
        assertEquals(true, crypto.invoke("secureEquals", Map.of("a", "secret", "b", "secret")));

        // 4. @extendedweb/uuid (v4, RFC 9562 v7 + timestamp, deterministic v5, shortId)
        AloftModuleClass uuid = reg.findClass("Uuid").orElseThrow();
        String v4 = String.valueOf(uuid.invoke("v4"));
        assertEquals(true, uuid.invoke("isValid", Map.of("value", v4)));
        assertEquals(4, uuid.invoke("version", Map.of("value", v4)));
        String v7 = String.valueOf(uuid.invoke("v7"));
        assertEquals(7, uuid.invoke("version", Map.of("value", v7)));
        long ts = ((Number) uuid.invoke("timestamp", Map.of("value", v7))).longValue();
        assertTrue(Math.abs(System.currentTimeMillis() - ts) < 10_000L);
        Object v5a = uuid.invoke("v5", Map.of("namespace", "url", "name", "https://extendedweb.io"));
        Object v5b = uuid.invoke("v5", Map.of("namespace", "url", "name", "https://extendedweb.io"));
        assertEquals(v5a, v5b);
        assertFalse(String.valueOf(uuid.invoke("shortId")).isBlank());

        // 5. @extendedweb/pdf (generate + inspect + extractText + table)
        AloftModuleClass pdf = reg.findClass("Pdf").orElseThrow();
        Map<String, Object> createdPdf = (Map<String, Object>) pdf.invoke("fromTable", Map.of(
                "title", "Q4 Report",
                "headers", List.of("Item", "Amount"),
                "rows", List.of(List.of("Aloft Pro", "$99"))
        ));
        Map<String, Object> pdfMeta = (Map<String, Object>) pdf.invoke("inspect", Map.of("base64", createdPdf.get("base64")));
        assertEquals(true, pdfMeta.get("valid"));
        assertEquals(1, pdfMeta.get("pageCount"));
        assertEquals("Q4 Report", pdfMeta.get("title"));
        assertTrue(String.valueOf(pdfMeta.get("text")).contains("Aloft Pro"));

        // 6. @extendedweb/xml (parse, stringify, XPath, XXE rejection)
        AloftModuleClass xml = reg.findClass("Xml").orElseThrow();
        String sampleXml = "<catalog><book id=\"1\"><title>Aloft Guide</title></book></catalog>";
        Map<String, Object> parsedXml = (Map<String, Object>) xml.invoke("parse", Map.of("xml", sampleXml));
        assertEquals("catalog", parsedXml.get("tag"));
        List<String> xpathRes = (List<String>) xml.invoke("xpath", Map.of("xml", sampleXml, "expression", "//book/title"));
        assertEquals(List.of("Aloft Guide"), xpathRes);
        assertEquals(false, xml.invoke("validate", Map.of("xml", "<!DOCTYPE foo [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]><a/>")));
        assertEquals("<user><name>Ada</name></user>", xml.invoke("stringify", Map.of("data", Map.of("name", "Ada"), "rootTag", "user")));

        // 7. @extendedweb/bitwise
        AloftModuleClass bw = reg.findClass("Bitwise").orElseThrow();
        assertEquals(2L, bw.invoke("and", Map.of("a", 6, "b", 3)));
        assertEquals(7L, bw.invoke("or", Map.of("a", 6, "b", 3)));
        assertEquals(5L, bw.invoke("xor", Map.of("a", 6, "b", 3)));
        assertEquals(16L, bw.invoke("shl", Map.of("a", 1, "bits", 4)));
        assertEquals(true, bw.invoke("hasBit", Map.of("value", 9, "bit", 3)));
        assertEquals(1L, bw.invoke("clearBit", Map.of("value", 9, "bit", 3)));
        assertEquals(2, bw.invoke("popcount", Map.of("a", 9)));
        assertEquals("00001001", bw.invoke("toBinary", Map.of("value", 9, "width", 8)));
        assertEquals(9L, bw.invoke("fromBinary", Map.of("binary", "0b1001")));

        // 8. @extendedweb/csv (JFlux FastCSV parse, stringify, file I/O)
        AloftModuleClass csv = reg.findClass("Csv").orElseThrow();
        List<Map<String, String>> csvObjs = (List<Map<String, String>>) csv.invoke("parse",
                Map.of("csv", "name,role\nAlice,admin\n\"Bob, Jr\",member\n", "headers", true));
        assertEquals(2, csvObjs.size());
        assertEquals("Bob, Jr", csvObjs.get(1).get("name"));
        String csvOut = String.valueOf(csv.invoke("stringify", Map.of("rows", csvObjs)));
        assertTrue(csvOut.contains("\"Bob, Jr\",member"));
        Path csvFile = tempDir.resolve("export.csv");
        csv.invoke("writeFile", Map.of("path", csvFile.toString(), "rows", List.of(List.of("k", "v"), List.of("lang", "aloft"))));
        List<List<String>> readBack = (List<List<String>>) csv.invoke("readFile", Map.of("path", csvFile.toString()));
        assertEquals(List.of("lang", "aloft"), readBack.get(1));

        // 9. @extendedweb/shell (allowlist enforcement + exec)
        AloftModuleClass shell = reg.findClass("Shell").orElseThrow();
        Map<String, Object> okExec = (Map<String, Object>) shell.invoke("exec", Map.of("command", "echo", "args", List.of("hello")));
        assertEquals(true, okExec.get("ok"));
        assertEquals("hello", String.valueOf(okExec.get("stdout")).trim());
        assertThrows(SecurityException.class, () -> shell.invoke("exec", Map.of("command", "rm", "args", List.of("-rf", "/"))));

        // 10. Live DebugServer: invoke .aloft update calling Encoding, Bitwise, Intl, Shell + POST /__aloft/pdf/render
        DebugServer server = new DebugServer(compiler, 0, false, true);
        try {
            int port = server.engine().getHttpLocalPort();
            String baseUrl = "http://127.0.0.1:" + port;
            HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

            HttpResponse<String> updRes = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/__aloft/update/StdHome/runChecks"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"args\":[]}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, updRes.statusCode());
            assertTrue(updRes.body().contains("\"mask\":9"), "Expected Bitwise.setBit(1,3)=9: " + updRes.body());
            assertTrue(updRes.body().contains("aloft-shell-ok"), "Expected Shell.exec output: " + updRes.body());
            assertTrue(updRes.body().contains("مرحبا Aloft"), "Expected Arabic Intl.t output: " + updRes.body());

            HttpResponse<byte[]> pdfHttp = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/__aloft/pdf/render"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"title\":\"Invoice #42\",\"lines\":[\"Total: $199\"]}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            assertEquals(200, pdfHttp.statusCode());
            assertEquals("application/pdf", pdfHttp.headers().firstValue("Content-Type").orElse(""));
            assertTrue(new String(pdfHttp.body(), StandardCharsets.ISO_8859_1).startsWith("%PDF-1.4"));
        } finally {
            server.stop();
        }
    }
}
