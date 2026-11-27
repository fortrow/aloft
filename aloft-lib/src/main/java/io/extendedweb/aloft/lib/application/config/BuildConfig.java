package io.extendedweb.aloft.lib.application.config;

import org.json.simple.JSONArray;
import org.json.simple.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Multi-target build configuration parsed from {@code settings.json} (or any project JSON config)
 * and overridable directly from the {@code ::project} declaration in {@code .aloft} source files.
 */
public class BuildConfig {

    public static final class BackendTargetConfig {
        private boolean enabled = true;
        private String mode = "fullstack"; // fullstack | mobile-web | backend-only
        private int httpPort = 8080;
        private int httpsPort = 8443;
        private boolean https = false;
        private boolean autoSelfSignedTls = false;
        private boolean exportable = true;
        private String certPath = "";
        private String keyPath = "";
        private String chainPath = "";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getMode() { return mode; }
        public void setMode(String mode) { if (mode != null && !mode.isBlank()) this.mode = mode.trim().toLowerCase(Locale.ROOT); }
        public int getHttpPort() { return httpPort; }
        public void setHttpPort(int httpPort) { if (httpPort > 0) this.httpPort = httpPort; }
        public int getHttpsPort() { return httpsPort; }
        public void setHttpsPort(int httpsPort) { if (httpsPort > 0) this.httpsPort = httpsPort; }
        public boolean isHttps() { return https; }
        public void setHttps(boolean https) { this.https = https; }
        public boolean isAutoSelfSignedTls() { return autoSelfSignedTls; }
        public void setAutoSelfSignedTls(boolean autoSelfSignedTls) { this.autoSelfSignedTls = autoSelfSignedTls; }
        public boolean isExportable() { return exportable; }
        public void setExportable(boolean exportable) { this.exportable = exportable; }
        public String getCertPath() { return certPath; }
        public void setCertPath(String certPath) { if (certPath != null) this.certPath = certPath; }
        public String getKeyPath() { return keyPath; }
        public void setKeyPath(String keyPath) { if (keyPath != null) this.keyPath = keyPath; }
        public String getChainPath() { return chainPath; }
        public void setChainPath(String chainPath) { if (chainPath != null) this.chainPath = chainPath; }
    }

    public static final class WebTargetConfig {
        private boolean enabled = true;
        private boolean mobileWeb = false;
        private boolean pwa = false;
        private String shortName = "";
        private String themeColor = "#2563eb";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public boolean isMobileWeb() { return mobileWeb; }
        public void setMobileWeb(boolean mobileWeb) { this.mobileWeb = mobileWeb; }
        public boolean isPwa() { return pwa; }
        public void setPwa(boolean pwa) { this.pwa = pwa; }
        public String getShortName() { return shortName; }
        public void setShortName(String shortName) { if (shortName != null) this.shortName = shortName; }
        public String getThemeColor() { return themeColor; }
        public void setThemeColor(String themeColor) { if (themeColor != null && !themeColor.isBlank()) this.themeColor = themeColor; }
    }

    public static final class DockerTargetConfig {
        private boolean enabled = false;
        private String buildImage = "maven:3.9.9-eclipse-temurin-25";
        private String baseImage = "eclipse-temurin:25-jre-alpine";
        private boolean compose = true;
        private String imageName = "";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getBuildImage() { return buildImage; }
        public void setBuildImage(String buildImage) { if (buildImage != null && !buildImage.isBlank()) this.buildImage = buildImage; }
        public String getBaseImage() { return baseImage; }
        public void setBaseImage(String baseImage) { if (baseImage != null && !baseImage.isBlank()) this.baseImage = baseImage; }
        public boolean isCompose() { return compose; }
        public void setCompose(boolean compose) { this.compose = compose; }
        public String getImageName() { return imageName; }
        public void setImageName(String imageName) { if (imageName != null) this.imageName = imageName; }
    }

    public static final class DesktopTargetConfig {
        private boolean enabled = false;
        private List<String> platforms = new ArrayList<>(List.of("windows", "linux", "macos"));
        private String windowsFormat = "exe";
        private List<String> linuxFormats = new ArrayList<>(List.of("appimage", "deb", "rpm"));
        private String macosToolkit = "swiftui";
        private String backendMode = "embedded"; // embedded | remote
        private String apiBaseUrl = "http://localhost:8080";
        private int windowWidth = 1200;
        private int windowHeight = 800;
        private boolean exportBackend = true;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public List<String> getPlatforms() { return Collections.unmodifiableList(platforms); }
        public void setPlatforms(List<String> platforms) {
            if (platforms != null && !platforms.isEmpty()) {
                this.platforms = normalizeList(platforms);
            }
        }
        public boolean hasPlatform(String p) { return platforms.contains(p.toLowerCase(Locale.ROOT)); }
        public String getWindowsFormat() { return windowsFormat; }
        public void setWindowsFormat(String windowsFormat) { if (windowsFormat != null && !windowsFormat.isBlank()) this.windowsFormat = windowsFormat.trim().toLowerCase(Locale.ROOT); }
        public List<String> getLinuxFormats() { return Collections.unmodifiableList(linuxFormats); }
        public void setLinuxFormats(List<String> linuxFormats) {
            if (linuxFormats != null && !linuxFormats.isEmpty()) {
                this.linuxFormats = normalizeList(linuxFormats);
            }
        }
        public boolean hasLinuxFormat(String fmt) { return linuxFormats.contains(fmt.toLowerCase(Locale.ROOT)); }
        public String getMacosToolkit() { return macosToolkit; }
        public void setMacosToolkit(String macosToolkit) { if (macosToolkit != null && !macosToolkit.isBlank()) this.macosToolkit = macosToolkit.trim().toLowerCase(Locale.ROOT); }
        public String getBackendMode() { return backendMode; }
        public void setBackendMode(String backendMode) { if (backendMode != null && !backendMode.isBlank()) this.backendMode = backendMode.trim().toLowerCase(Locale.ROOT); }
        public String getApiBaseUrl() { return apiBaseUrl; }
        public void setApiBaseUrl(String apiBaseUrl) { if (apiBaseUrl != null && !apiBaseUrl.isBlank()) this.apiBaseUrl = apiBaseUrl.trim(); }
        public int getWindowWidth() { return windowWidth; }
        public void setWindowWidth(int windowWidth) { if (windowWidth > 200) this.windowWidth = windowWidth; }
        public int getWindowHeight() { return windowHeight; }
        public void setWindowHeight(int windowHeight) { if (windowHeight > 200) this.windowHeight = windowHeight; }
        public boolean isExportBackend() { return exportBackend; }
        public void setExportBackend(boolean exportBackend) { this.exportBackend = exportBackend; }
    }

    public static final class AndroidTargetConfig {
        private boolean enabled = false;
        private String applicationId = "com.example.aloftapp";
        private int minSdk = 26;
        private int targetSdk = 35;
        private int compileSdk = 35;
        private String apiBaseUrl = "http://10.0.2.2:8080";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getApplicationId() { return applicationId; }
        public void setApplicationId(String applicationId) { if (applicationId != null && !applicationId.isBlank()) this.applicationId = applicationId.trim(); }
        public int getMinSdk() { return minSdk; }
        public void setMinSdk(int minSdk) { if (minSdk >= 21) this.minSdk = minSdk; }
        public int getTargetSdk() { return targetSdk; }
        public void setTargetSdk(int targetSdk) { if (targetSdk >= 21) this.targetSdk = targetSdk; }
        public int getCompileSdk() { return compileSdk; }
        public void setCompileSdk(int compileSdk) { if (compileSdk >= 21) this.compileSdk = compileSdk; }
        public String getApiBaseUrl() { return apiBaseUrl; }
        public void setApiBaseUrl(String apiBaseUrl) { if (apiBaseUrl != null && !apiBaseUrl.isBlank()) this.apiBaseUrl = apiBaseUrl.trim(); }
    }

    public static final class IosTargetConfig {
        private boolean enabled = false;
        private String bundleId = "com.example.aloftapp";
        private String deploymentTarget = "16.0";
        private String macosDeploymentTarget = "13.0";
        private String apiBaseUrl = "http://localhost:8080";
        private String teamId = "";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getBundleId() { return bundleId; }
        public void setBundleId(String bundleId) { if (bundleId != null && !bundleId.isBlank()) this.bundleId = bundleId.trim(); }
        public String getDeploymentTarget() { return deploymentTarget; }
        public void setDeploymentTarget(String deploymentTarget) { if (deploymentTarget != null && !deploymentTarget.isBlank()) this.deploymentTarget = deploymentTarget.trim(); }
        public String getMacosDeploymentTarget() { return macosDeploymentTarget; }
        public void setMacosDeploymentTarget(String macosDeploymentTarget) { if (macosDeploymentTarget != null && !macosDeploymentTarget.isBlank()) this.macosDeploymentTarget = macosDeploymentTarget.trim(); }
        public String getApiBaseUrl() { return apiBaseUrl; }
        public void setApiBaseUrl(String apiBaseUrl) { if (apiBaseUrl != null && !apiBaseUrl.isBlank()) this.apiBaseUrl = apiBaseUrl.trim(); }
        public String getTeamId() { return teamId; }
        public void setTeamId(String teamId) { if (teamId != null) this.teamId = teamId.trim(); }
    }

    private String outDir = "dist";
    private String styleFramework = "aloft-ui";
    private boolean selectableText = true;
    private final BackendTargetConfig backend = new BackendTargetConfig();
    private final WebTargetConfig web = new WebTargetConfig();
    private final DockerTargetConfig docker = new DockerTargetConfig();
    private final DesktopTargetConfig desktop = new DesktopTargetConfig();
    private final AndroidTargetConfig android = new AndroidTargetConfig();
    private final IosTargetConfig ios = new IosTargetConfig();

    public BuildConfig() { }

    public static BuildConfig fromJson(JSONObject buildObj, String defaultPkg, String defaultName) {
        BuildConfig cfg = new BuildConfig();
        String safePkg = (defaultPkg != null && !defaultPkg.isBlank()) ? defaultPkg.trim() : "com.example.aloftapp";
        String safeName = (defaultName != null && !defaultName.isBlank()) ? defaultName.trim() : "aloft-app";
        cfg.android.setApplicationId(safePkg);
        cfg.ios.setBundleId(safePkg);
        cfg.web.setShortName(safeName);
        cfg.docker.setImageName(safeName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "-"));

        if (buildObj == null) return cfg;

        if (buildObj.get("outDir") instanceof String s && !s.isBlank()) cfg.outDir = s.trim();
        if (buildObj.get("styleFramework") instanceof String s && !s.isBlank()) cfg.styleFramework = s.trim().toLowerCase(Locale.ROOT);
        if (buildObj.get("selectableText") instanceof Boolean b) cfg.selectableText = b;

        if (buildObj.get("targets") instanceof JSONObject targets) {
            applyTargetMaps(cfg, targets);
        } else {
            applyTargetMaps(cfg, buildObj);
        }
        return cfg;
    }

    private static void applyTargetMaps(BuildConfig cfg, Map<?, ?> root) {
        if (root.get("backend") instanceof Map<?, ?> m) cfg.applyBackendMap(m);
        if (root.get("web") instanceof Map<?, ?> m) cfg.applyWebMap(m);
        if (root.get("docker") instanceof Map<?, ?> m) cfg.applyDockerMap(m);
        if (root.get("desktop") instanceof Map<?, ?> m) cfg.applyDesktopMap(m);
        if (root.get("android") instanceof Map<?, ?> m) cfg.applyAndroidMap(m);
        if (root.get("ios") instanceof Map<?, ?> m) cfg.applyIosMap(m);
    }

    public void applyBackendMap(Map<?, ?> m) {
        if (m == null) return;
        if (m.containsKey("enabled")) backend.setEnabled(asBool(m.get("enabled"), backend.isEnabled()));
        if (m.containsKey("mode")) backend.setMode(asStr(m.get("mode")));
        if (m.containsKey("httpPort")) backend.setHttpPort(asInt(m.get("httpPort"), backend.getHttpPort()));
        if (m.containsKey("httpsPort")) backend.setHttpsPort(asInt(m.get("httpsPort"), backend.getHttpsPort()));
        if (m.containsKey("https")) backend.setHttps(asBool(m.get("https"), backend.isHttps()));
        if (m.containsKey("autoSelfSignedTls")) backend.setAutoSelfSignedTls(asBool(m.get("autoSelfSignedTls"), backend.isAutoSelfSignedTls()));
        if (m.containsKey("exportable")) backend.setExportable(asBool(m.get("exportable"), backend.isExportable()));
        if (m.containsKey("certPath")) backend.setCertPath(asStr(m.get("certPath")));
        if (m.containsKey("keyPath")) backend.setKeyPath(asStr(m.get("keyPath")));
        if (m.containsKey("chainPath")) backend.setChainPath(asStr(m.get("chainPath")));
    }

    public void applyWebMap(Map<?, ?> m) {
        if (m == null) return;
        if (m.containsKey("enabled")) web.setEnabled(asBool(m.get("enabled"), web.isEnabled()));
        if (m.containsKey("mobileWeb")) web.setMobileWeb(asBool(m.get("mobileWeb"), web.isMobileWeb()));
        if (m.containsKey("pwa")) web.setPwa(asBool(m.get("pwa"), web.isPwa()));
        if (m.containsKey("shortName")) web.setShortName(asStr(m.get("shortName")));
        if (m.containsKey("themeColor")) web.setThemeColor(asStr(m.get("themeColor")));
    }

    public void applyDockerMap(Map<?, ?> m) {
        if (m == null) return;
        if (m.containsKey("enabled")) docker.setEnabled(asBool(m.get("enabled"), docker.isEnabled()));
        if (m.containsKey("buildImage")) docker.setBuildImage(asStr(m.get("buildImage")));
        if (m.containsKey("baseImage")) docker.setBaseImage(asStr(m.get("baseImage")));
        if (m.containsKey("compose")) docker.setCompose(asBool(m.get("compose"), docker.isCompose()));
        if (m.containsKey("imageName")) docker.setImageName(asStr(m.get("imageName")));
    }

    public void applyDesktopMap(Map<?, ?> m) {
        if (m == null) return;
        if (m.containsKey("enabled")) desktop.setEnabled(asBool(m.get("enabled"), desktop.isEnabled()));
        if (m.containsKey("platforms")) desktop.setPlatforms(asStrList(m.get("platforms")));
        if (m.containsKey("windowsFormat")) desktop.setWindowsFormat(asStr(m.get("windowsFormat")));
        if (m.containsKey("linuxFormats")) desktop.setLinuxFormats(asStrList(m.get("linuxFormats")));
        if (m.containsKey("linuxFormat")) desktop.setLinuxFormats(asStrList(m.get("linuxFormat")));
        if (m.containsKey("macosToolkit")) desktop.setMacosToolkit(asStr(m.get("macosToolkit")));
        if (m.containsKey("backendMode")) desktop.setBackendMode(asStr(m.get("backendMode")));
        if (m.containsKey("apiBaseUrl")) desktop.setApiBaseUrl(asStr(m.get("apiBaseUrl")));
        if (m.containsKey("windowWidth")) desktop.setWindowWidth(asInt(m.get("windowWidth"), desktop.getWindowWidth()));
        if (m.containsKey("windowHeight")) desktop.setWindowHeight(asInt(m.get("windowHeight"), desktop.getWindowHeight()));
        if (m.containsKey("exportBackend")) desktop.setExportBackend(asBool(m.get("exportBackend"), desktop.isExportBackend()));
    }

    public void applyAndroidMap(Map<?, ?> m) {
        if (m == null) return;
        if (m.containsKey("enabled")) android.setEnabled(asBool(m.get("enabled"), android.isEnabled()));
        if (m.containsKey("applicationId")) android.setApplicationId(asStr(m.get("applicationId")));
        if (m.containsKey("minSdk")) android.setMinSdk(asInt(m.get("minSdk"), android.getMinSdk()));
        if (m.containsKey("targetSdk")) android.setTargetSdk(asInt(m.get("targetSdk"), android.getTargetSdk()));
        if (m.containsKey("compileSdk")) android.setCompileSdk(asInt(m.get("compileSdk"), android.getCompileSdk()));
        if (m.containsKey("apiBaseUrl")) android.setApiBaseUrl(asStr(m.get("apiBaseUrl")));
    }

    public void applyIosMap(Map<?, ?> m) {
        if (m == null) return;
        if (m.containsKey("enabled")) ios.setEnabled(asBool(m.get("enabled"), ios.isEnabled()));
        if (m.containsKey("bundleId")) ios.setBundleId(asStr(m.get("bundleId")));
        if (m.containsKey("deploymentTarget")) ios.setDeploymentTarget(asStr(m.get("deploymentTarget")));
        if (m.containsKey("macosDeploymentTarget")) ios.setMacosDeploymentTarget(asStr(m.get("macosDeploymentTarget")));
        if (m.containsKey("apiBaseUrl")) ios.setApiBaseUrl(asStr(m.get("apiBaseUrl")));
        if (m.containsKey("teamId")) ios.setTeamId(asStr(m.get("teamId")));
    }

    /**
     * Enables only the named target identifiers (e.g. {@code ["backend", "web", "docker", "desktop", "android", "ios"]}).
     */
    public void selectTargets(List<String> targetNames) {
        if (targetNames == null || targetNames.isEmpty()) return;
        Set<String> set = new LinkedHashSet<>();
        for (String t : targetNames) {
            if (t != null && !t.isBlank()) set.add(t.trim().toLowerCase(Locale.ROOT));
        }
        if (set.contains("all")) {
            backend.setEnabled(true);
            web.setEnabled(true);
            docker.setEnabled(true);
            desktop.setEnabled(true);
            android.setEnabled(true);
            ios.setEnabled(true);
            return;
        }
        boolean hasWeb = set.contains("web") || set.contains("mobile-web") || set.contains("fullstack");
        boolean hasBackend = set.contains("backend") || set.contains("backend-only") || set.contains("server") || set.contains("fullstack") || hasWeb || set.contains("docker");
        backend.setEnabled(hasBackend);
        web.setEnabled(hasWeb);
        if (set.contains("mobile-web")) {
            web.setMobileWeb(true);
            web.setPwa(true);
            backend.setMode("mobile-web");
        } else if (set.contains("backend-only") && !hasWeb) {
            backend.setMode("backend-only");
        }
        docker.setEnabled(set.contains("docker"));
        desktop.setEnabled(set.contains("desktop") || set.contains("windows") || set.contains("linux") || set.contains("macos"));
        android.setEnabled(set.contains("android") || set.contains("mobile"));
        ios.setEnabled(set.contains("ios") || set.contains("apple") || set.contains("mobile") || set.contains("macos"));
    }

    public List<String> enabledTargetSummary() {
        List<String> out = new ArrayList<>();
        if (backend.isEnabled()) out.add("backend(" + backend.getMode() + ")");
        if (web.isEnabled()) out.add(web.isMobileWeb() ? "web(mobile-web)" : "web");
        if (docker.isEnabled()) out.add("docker");
        if (desktop.isEnabled()) out.add("desktop(" + String.join(",", desktop.getPlatforms()) + ")");
        if (android.isEnabled()) out.add("android");
        if (ios.isEnabled()) out.add("ios");
        return out;
    }

    public String getOutDir() { return outDir; }
    public void setOutDir(String outDir) { if (outDir != null && !outDir.isBlank()) this.outDir = outDir.trim(); }
    public String getStyleFramework() { return styleFramework; }
    public void setStyleFramework(String styleFramework) { if (styleFramework != null && !styleFramework.isBlank()) this.styleFramework = styleFramework.trim().toLowerCase(Locale.ROOT); }
    public boolean isSelectableText() { return selectableText; }
    public void setSelectableText(boolean selectableText) { this.selectableText = selectableText; }

    public BackendTargetConfig getBackend() { return backend; }
    public WebTargetConfig getWeb() { return web; }
    public DockerTargetConfig getDocker() { return docker; }
    public DesktopTargetConfig getDesktop() { return desktop; }
    public AndroidTargetConfig getAndroid() { return android; }
    public IosTargetConfig getIos() { return ios; }

    private static List<String> normalizeList(List<String> in) {
        List<String> out = new ArrayList<>();
        for (String s : in) {
            if (s != null && !s.isBlank()) out.add(s.trim().toLowerCase(Locale.ROOT));
        }
        return out;
    }

    private static String asStr(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static boolean asBool(Object v, boolean def) {
        if (v instanceof Boolean b) return b;
        if (v == null) return def;
        String s = String.valueOf(v).trim().toLowerCase(Locale.ROOT);
        if ("true".equals(s)) return true;
        if ("false".equals(s)) return false;
        return def;
    }

    private static int asInt(Object v, int def) {
        if (v instanceof Number n) return n.intValue();
        if (v == null) return def;
        try { return Integer.parseInt(String.valueOf(v).trim()); } catch (NumberFormatException ignored) { return def; }
    }

    private static List<String> asStrList(Object v) {
        List<String> out = new ArrayList<>();
        if (v instanceof JSONArray arr) {
            for (Object item : arr) if (item != null) out.add(String.valueOf(item).trim());
        } else if (v instanceof List<?> list) {
            for (Object item : list) if (item != null) out.add(String.valueOf(item).trim());
        } else if (v != null) {
            for (String part : String.valueOf(v).split(",")) {
                if (!part.isBlank()) out.add(part.trim());
            }
        }
        return out;
    }
}
