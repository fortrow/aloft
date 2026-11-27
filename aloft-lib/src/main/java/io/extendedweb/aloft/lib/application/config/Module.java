package io.extendedweb.aloft.lib.application.config;

import org.json.simple.JSONObject;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Declares a single Aloft module dependency inside {@code settings.json} under {@code "modules"}.
 *
 * <p>Supports registry packages (e.g. {@code "@extendedweb/websockets": "^1.0.0"}), local directories
 * ({@code "path": "./modules/camera"}), JAR files ({@code "jar": "./libs/my-module.jar"}), and per-module
 * runtime configuration ({@code "config": { ... }}).
 */
public class Module {

    private final String id;
    private final String version;
    private final String source;
    private final String path;
    private final String jar;
    private final String entryClass;
    private final boolean enabled;
    private final Map<String, Object> config;

    public Module(String id,
                  String version,
                  String source,
                  String path,
                  String jar,
                  String entryClass,
                  boolean enabled,
                  Map<String, Object> config) {
        this.id = id;
        this.version = version != null ? version : "*";
        this.source = source != null ? source : "registry";
        this.path = path;
        this.jar = jar;
        this.entryClass = entryClass;
        this.enabled = enabled;
        this.config = config == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(config));
    }

    public String getId() { return id; }
    public String getVersion() { return version; }
    public String getSource() { return source; }
    public String getPath() { return path; }
    public String getJar() { return jar; }
    public String getEntryClass() { return entryClass; }
    public boolean isEnabled() { return enabled; }
    public Map<String, Object> getConfig() { return config; }

    public static Module fromSimpleVersion(String id, String versionOrPath) {
        if (versionOrPath != null && (versionOrPath.startsWith("./") || versionOrPath.startsWith("../") || versionOrPath.startsWith("/") || versionOrPath.startsWith("file:"))) {
            String clean = versionOrPath.startsWith("file:") ? versionOrPath.substring(5) : versionOrPath;
            boolean isJar = clean.endsWith(".jar");
            return new Module(id, "*", "local", isJar ? null : clean, isJar ? clean : null, null, true, Collections.emptyMap());
        }
        return new Module(id, versionOrPath, "registry", null, null, null, true, Collections.emptyMap());
    }

    public static Module fromJsonObject(String fallbackId, JSONObject obj) {
        String id = str(obj, "id");
        if (id == null || id.isBlank()) id = str(obj, "name");
        if (id == null || id.isBlank()) id = fallbackId;
        String version = str(obj, "version");
        String path = str(obj, "path");
        String jar = str(obj, "jar");
        String entryClass = str(obj, "entryClass");
        String source = str(obj, "source");
        if (source == null || source.isBlank()) {
            source = (path != null || jar != null) ? "local" : "registry";
        }
        boolean enabled = !(obj.get("enabled") instanceof Boolean b) || b;
        Map<String, Object> cfg = new LinkedHashMap<>();
        if (obj.get("config") instanceof JSONObject c) {
            for (Object k : c.keySet()) {
                if (k != null) cfg.put(k.toString(), c.get(k));
            }
        }
        return new Module(id, version, source, path, jar, entryClass, enabled, cfg);
    }

    private static String str(JSONObject obj, String key) {
        Object v = obj.get(key);
        return v == null ? null : v.toString();
    }
}
