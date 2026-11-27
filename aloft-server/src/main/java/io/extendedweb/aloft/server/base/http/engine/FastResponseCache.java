package io.extendedweb.aloft.server.base.http.engine;

import com.fortrow.jflux.crypto.builtin.SHA;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPOutputStream;

/**
 * Bounded in-memory response cache with pre-computed SHA-256 ETag and pre-compressed GZIP payload.
 */
public final class FastResponseCache {

    private final int maxEntries;
    private final long maxEntryBytes;
    private final boolean gzipEnabled;
    private final int gzipMinBytes;
    private final ConcurrentHashMap<String, CachedEntry> entries = new ConcurrentHashMap<>();

    public FastResponseCache(int maxEntries, long maxEntryBytes, boolean gzipEnabled, int gzipMinBytes) {
        this.maxEntries = Math.max(0, maxEntries);
        this.maxEntryBytes = Math.max(0L, maxEntryBytes);
        this.gzipEnabled = gzipEnabled;
        this.gzipMinBytes = Math.max(64, gzipMinBytes);
    }

    public CachedEntry get(String key) {
        if (maxEntries == 0 || key == null) return null;
        return entries.get(key);
    }

    public CachedEntry put(String key, int status, String contentType, Map<String, String> headers, byte[] rawBytes, String explicitEtag) {
        if (maxEntries == 0 || key == null || rawBytes == null || rawBytes.length > maxEntryBytes) {
            return null;
        }
        if (entries.size() >= maxEntries) {
            evictQuarter();
        }
        String etag = (explicitEtag != null && !explicitEtag.isBlank())
                ? explicitEtag
                : ("\"" + SHA.get256(rawBytes).substring(0, 24) + "\"");
        byte[] gzipped = null;
        if (gzipEnabled && rawBytes.length >= gzipMinBytes && isCompressible(contentType)) {
            byte[] compressed = gzip(rawBytes);
            if (compressed != null && compressed.length < rawBytes.length) {
                gzipped = compressed;
            }
        }
        Map<String, String> safeHeaders = headers == null || headers.isEmpty()
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(headers));
        CachedEntry entry = new CachedEntry(status, contentType, safeHeaders, rawBytes, gzipped, etag);
        entries.put(key, entry);
        return entry;
    }

    public void invalidate(String key) {
        if (key != null) entries.remove(key);
    }

    public void clear() {
        entries.clear();
    }

    public int size() {
        return entries.size();
    }

    public static boolean isCompressible(String contentType) {
        if (contentType == null) return false;
        String ct = contentType.toLowerCase(Locale.ROOT);
        return ct.startsWith("text/")
                || ct.contains("json")
                || ct.contains("javascript")
                || ct.contains("xml")
                || ct.contains("svg");
    }

    public static byte[] gzip(byte[] raw) {
        if (raw == null || raw.length == 0) return raw;
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream(raw.length / 2);
             GZIPOutputStream gz = new GZIPOutputStream(baos)) {
            gz.write(raw);
            gz.finish();
            return baos.toByteArray();
        } catch (IOException e) {
            return null;
        }
    }

    private void evictQuarter() {
        int toRemove = Math.max(1, maxEntries / 4);
        Iterator<String> it = entries.keySet().iterator();
        while (toRemove > 0 && it.hasNext()) {
            it.next();
            it.remove();
            toRemove--;
        }
    }

    public record CachedEntry(
            int status,
            String contentType,
            Map<String, String> headers,
            byte[] rawBytes,
            byte[] gzipBytes,
            String etag
    ) { }
}
