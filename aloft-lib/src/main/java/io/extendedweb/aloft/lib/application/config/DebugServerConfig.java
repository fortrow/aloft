package io.extendedweb.aloft.lib.application.config;

import org.json.simple.JSONObject;

public class DebugServerConfig {

    private final boolean httpsEnabled;
    private final boolean hotReloadEnabled;
    private final int httpPort;
    private final int httpsPort;
    private final int hotReloadPort;
    private final boolean bindAll;

    public DebugServerConfig(JSONObject json) {
        if (json == null) json = new JSONObject();
        this.httpsEnabled = bool(json.get("https"), false);
        this.hotReloadEnabled = bool(json.get("enable-hot-reload"), true);
        JSONObject ports = obj(json.get("ports"));
        this.httpPort = integer(ports.get("http"), 8181);
        this.httpsPort = integer(ports.get("https"), 8182);
        this.hotReloadPort = integer(ports.get("hot-reload"), 3030);
        this.bindAll = bool(json.get("bind-all"), false);
    }

    public boolean isHttpsEnabled() { return httpsEnabled; }
    public boolean isHotReloadEnabled() { return hotReloadEnabled; }
    public int getHttpPort() { return httpPort; }
    public int getHttpsPort() { return httpsPort; }
    public int getHotReloadPort() { return hotReloadPort; }
    public boolean isBindAll() { return bindAll; }

    private static JSONObject obj(Object v) {
        return v instanceof JSONObject o ? o : new JSONObject();
    }

    private static boolean bool(Object v, boolean fallback) {
        if (v instanceof Boolean b) return b;
        if (v instanceof String s) return Boolean.parseBoolean(s);
        return fallback;
    }

    private static int integer(Object v, int fallback) {
        if (v instanceof Number n) return n.intValue();
        if (v instanceof String s) {
            try { return Integer.parseInt(s); } catch (NumberFormatException ignored) { }
        }
        return fallback;
    }
}
