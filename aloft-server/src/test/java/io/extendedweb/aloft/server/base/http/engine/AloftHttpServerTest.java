package io.extendedweb.aloft.server.base.http.engine;

import com.fortrow.jflux.ssl.SslCertKeyPair;
import com.fortrow.jflux.ssl.keystore.JavaKeyStore;
import com.fortrow.jflux.ssl.selfsigned.SelfSignedSSL;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.*;

class AloftHttpServerTest {

    @Test
    void routingParamsBodyAndSecurityHeaders() throws Exception {
        FastRouter router = new FastRouter()
                .get("/ping", (req, res) -> res.text("pong"))
                .get("/users/:id/posts/*", (req, res) -> res.json("{\"id\":\"" + req.pathParam("id") + "\",\"q\":\"" + req.queryParam("sort") + "\"}"))
                .post("/echo", (req, res) -> res.text(req.bodyText()));

        AloftServerConfig config = AloftServerConfig.builder()
                .bindHost("127.0.0.1")
                .httpPort(0)
                .securityPolicy(AloftSecurityPolicy.builder()
                        .maxBodyBytes(64)
                        .maxUriLength(128)
                        .disableRateLimit()
                        .build())
                .build();

        try (AloftHttpServer server = new AloftHttpServer(config, router).start()) {
            int port = server.getHttpLocalPort();
            HttpClient client = HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();

            // 1. Exact route + security headers + no Server leak
            HttpResponse<String> ping = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/ping")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, ping.statusCode());
            assertEquals("pong", ping.body());
            assertEquals("nosniff", ping.headers().firstValue("X-Content-Type-Options").orElse(""));
            assertEquals("DENY", ping.headers().firstValue("X-Frame-Options").orElse(""));
            assertTrue(ping.headers().firstValue("Content-Security-Policy").isPresent());
            assertTrue(ping.headers().firstValue("Server").isEmpty(), "Server header should be hidden");
            assertTrue(ping.headers().firstValue("Strict-Transport-Security").isEmpty(), "HSTS must only be sent over HTTPS");

            // 2. Dynamic :param + wildcard + query string
            HttpResponse<String> user = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/users/42/posts/latest?sort=asc")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, user.statusCode());
            assertEquals("{\"id\":\"42\",\"q\":\"asc\"}", user.body());

            // 3. POST echo within limit & 413 when exceeding limit
            HttpResponse<String> echo = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/echo"))
                            .POST(HttpRequest.BodyPublishers.ofString("hello aloft"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, echo.statusCode());
            assertEquals("hello aloft", echo.body());

            HttpResponse<String> tooLarge = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/echo"))
                            .POST(HttpRequest.BodyPublishers.ofString("x".repeat(200)))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(413, tooLarge.statusCode());

            // 4. 405 Method Not Allowed on wrong method for existing path
            HttpResponse<String> wrongMethod = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/ping"))
                            .DELETE()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(405, wrongMethod.statusCode());
            assertTrue(wrongMethod.headers().firstValue("Allow").orElse("").contains("GET"));

            // 5. Path traversal & oversized URI rejection (raw socket so client doesn't normalize)
            assertEquals(400, rawHttpStatus(port, "GET /users/%2e%2e/secret HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n"));
            assertEquals(414, rawHttpStatus(port, "GET /" + "a".repeat(200) + " HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n"));
            assertEquals(405, rawHttpStatus(port, "TRACE /ping HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n"));
        }
    }

    @Test
    void tls13Http2AndHttpToHttpsRedirect(@TempDir Path tempDir) throws Exception {
        SslCertKeyPair certPair = SelfSignedSSL.create(
                tempDir.toString(), "test-server",
                "US", "NY", "NYC", "Aloft", "Test",
                "localhost", "DNS:localhost", "IP:127.0.0.1");
        JavaKeyStore jks = new JavaKeyStore(certPair, "TLSv1.3");

        FastRouter router = new FastRouter()
                .get("/secure", (req, res) -> res.json("{\"secure\":" + req.isSecure() + ",\"proto\":\"" + req.protocol() + "\"}"));

        AloftServerConfig config = AloftServerConfig.builder()
                .bindHost("127.0.0.1")
                .httpPort(0)
                .httpsPort(0)
                .tls(jks)
                .http2Enabled(true)
                .redirectHttpToHttps(true)
                .securityPolicy(AloftSecurityPolicy.builder().disableRateLimit().build())
                .build();

        try (AloftHttpServer server = new AloftHttpServer(config, router).start()) {
            int httpPort = server.getHttpLocalPort();
            int httpsPort = server.getHttpsLocalPort();

            HttpClient client = HttpClient.newBuilder()
                    .sslContext(trustAllSslContext())
                    .version(HttpClient.Version.HTTP_2)
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();

            // 1. HTTPS over TLS 1.3 + HTTP/2 (ALPN h2)
            HttpResponse<String> httpsRes = client.send(
                    HttpRequest.newBuilder(URI.create("https://127.0.0.1:" + httpsPort + "/secure")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, httpsRes.statusCode());
            assertEquals(HttpClient.Version.HTTP_2, httpsRes.version(), "Expected HTTP/2 negotiated via ALPN");
            assertEquals("TLSv1.3", httpsRes.sslSession().orElseThrow().getProtocol(), "Expected TLSv1.3");
            assertTrue(httpsRes.headers().firstValue("Strict-Transport-Security").orElse("").contains("max-age="));
            assertTrue(httpsRes.body().contains("\"secure\":true"));

            // 2. HTTP -> HTTPS 308 Permanent Redirect
            HttpResponse<String> redirectRes = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + httpPort + "/secure?x=1")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(308, redirectRes.statusCode());
            assertEquals("https://127.0.0.1:" + httpsPort + "/secure?x=1",
                    redirectRes.headers().firstValue("Location").orElse(""));
        }
    }

    @Test
    void rateLimitingGzipAndEtagCache() throws Exception {
        String largeBody = "Aloft high-speed server payload. ".repeat(200);
        AtomicInteger handlerCalls = new AtomicInteger();

        FastRouter router = new FastRouter()
                .get("/cached", (req, res) -> {
                    handlerCalls.incrementAndGet();
                    res.text(largeBody).cacheable("/cached");
                });

        AloftServerConfig config = AloftServerConfig.builder()
                .bindHost("127.0.0.1")
                .httpPort(0)
                .gzip(true, 256)
                .responseCache(64, 1024 * 1024)
                .securityPolicy(AloftSecurityPolicy.builder()
                        .rateLimit(true, 5, 10_000L)
                        .build())
                .build();

        try (AloftHttpServer server = new AloftHttpServer(config, router).start()) {
            int port = server.getHttpLocalPort();
            HttpClient client = HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .build();

            // 1. First request populates cache and returns GZIP + ETag
            HttpResponse<byte[]> r1 = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/cached"))
                            .header("Accept-Encoding", "gzip")
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            assertEquals(200, r1.statusCode());
            assertEquals("gzip", r1.headers().firstValue("Content-Encoding").orElse(""));
            String etag = r1.headers().firstValue("ETag").orElse("");
            assertFalse(etag.isBlank());
            assertEquals(largeBody, gunzip(r1.body()));
            assertEquals(1, handlerCalls.get());

            // 2. Second request served directly from cache (handler NOT called again)
            HttpResponse<byte[]> r2 = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/cached"))
                            .header("Accept-Encoding", "gzip")
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            assertEquals(200, r2.statusCode());
            assertEquals(1, handlerCalls.get());
            assertEquals(1, server.metrics().cacheHits());

            // 3. Conditional If-None-Match -> 304 Not Modified
            HttpResponse<byte[]> r3 = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/cached"))
                            .header("If-None-Match", etag)
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            assertEquals(304, r3.statusCode());
            assertEquals(0, r3.body().length);

            // 4. Exhaust remaining rate-limit tokens -> 429 Too Many Requests + Retry-After
            int status429 = 0;
            for (int i = 0; i < 6; i++) {
                HttpResponse<String> resp = client.send(
                        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/cached")).GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() == 429) {
                    status429++;
                    assertTrue(resp.headers().firstValue("Retry-After").isPresent());
                }
            }
            assertTrue(status429 > 0, "Expected 429 Too Many Requests once bucket is exhausted");
            assertTrue(server.metrics().rateLimited() > 0);
        }
    }

    @Test
    void virtualThreadThroughputSmokeBenchmark() throws Exception {
        FastRouter router = new FastRouter()
                .get("/bench", (req, res) -> res.text("ok").cacheable("/bench"));

        AloftServerConfig config = AloftServerConfig.builder()
                .bindHost("127.0.0.1")
                .httpPort(0)
                .virtualThreadsEnabled(true)
                .securityPolicy(AloftSecurityPolicy.builder().disableRateLimit().build())
                .build();

        try (AloftHttpServer server = new AloftHttpServer(config, router).start();
             var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            int port = server.getHttpLocalPort();
            HttpClient client = HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .executor(pool)
                    .build();
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/bench"))
                    .GET().build();

            // Warmup
            for (int i = 0; i < 100; i++) {
                assertEquals(200, client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode());
            }

            int total = 2000;
            long startNanos = System.nanoTime();
            List<CompletableFuture<Integer>> futures = new ArrayList<>(total);
            for (int i = 0; i < total; i++) {
                futures.add(client.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                        .thenApply(HttpResponse::statusCode));
            }
            for (CompletableFuture<Integer> f : futures) {
                assertEquals(200, f.join());
            }
            double elapsedSec = (System.nanoTime() - startNanos) / 1_000_000_000.0;
            double rps = total / elapsedSec;
            System.out.printf("[AloftHttpServer Benchmark] %d concurrent requests in %.3fs (%.0f req/s, cacheHits=%d)%n",
                    total, elapsedSec, rps, server.metrics().cacheHits());
            assertTrue(rps > 500, "Expected high concurrent throughput, got " + rps + " req/s");
        }
    }

    private static int rawHttpStatus(int port, String rawRequest) throws Exception {
        try (Socket s = new Socket("127.0.0.1", port)) {
            s.setSoTimeout(3000);
            OutputStream out = s.getOutputStream();
            out.write(rawRequest.getBytes(StandardCharsets.US_ASCII));
            out.flush();
            InputStream in = s.getInputStream();
            byte[] buf = new byte[512];
            int n = in.read(buf);
            assertTrue(n > 12, "Expected HTTP status line");
            String firstLine = new String(buf, 0, n, StandardCharsets.US_ASCII).split("\r\n")[0];
            String[] parts = firstLine.split(" ");
            return Integer.parseInt(parts[1]);
        }
    }

    private static String gunzip(byte[] compressed) throws Exception {
        try (GZIPInputStream gis = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
            return new String(gis.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static SSLContext trustAllSslContext() throws Exception {
        TrustManager[] trustAll = new TrustManager[]{
                new X509TrustManager() {
                    public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                    public void checkClientTrusted(X509Certificate[] certs, String authType) { }
                    public void checkServerTrusted(X509Certificate[] certs, String authType) { }
                }
        };
        SSLContext ctx = SSLContext.getInstance("TLSv1.3");
        ctx.init(null, trustAll, new SecureRandom());
        return ctx;
    }
}
