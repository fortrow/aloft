package io.extendedweb.aloft.lib.modules;

import java.util.*;

/**
 * Dynamic multi-platform target specifications returned by an {@link AloftPlatformBridge}, allowing
 * Java module developers to declaratively contribute browser JS, Rust desktop/shared modules &amp; crates,
 * Android manifest permissions/features/intent-filters/Gradle deps/Java bridges, and iOS
 * {@code Info.plist}/entitlements/frameworks/Swift bridges from a single Java module.
 */
public final class AloftTargetSpecs {

    private AloftTargetSpecs() {}

    // =========================================================================
    // 1. Browser / Web target specification
    // =========================================================================
    public static final class WebSpec {
        private final String featureDetectExpression;
        private final String jsImplementation;
        private final List<String> permissionsPolicyDirectives;
        private final Map<String, String> metaTags;

        private WebSpec(Builder b) {
            this.featureDetectExpression = b.featureDetectExpression != null ? b.featureDetectExpression : "true";
            this.jsImplementation = b.jsImplementation != null ? b.jsImplementation : "";
            this.permissionsPolicyDirectives = Collections.unmodifiableList(new ArrayList<>(b.permissionsPolicyDirectives));
            this.metaTags = Collections.unmodifiableMap(new LinkedHashMap<>(b.metaTags));
        }

        public String getFeatureDetectExpression() { return featureDetectExpression; }
        public String getJsImplementation() { return jsImplementation; }
        public List<String> getPermissionsPolicyDirectives() { return permissionsPolicyDirectives; }
        public Map<String, String> getMetaTags() { return metaTags; }

        public static Builder builder() { return new Builder(); }

        public static final class Builder {
            private String featureDetectExpression = "true";
            private String jsImplementation = "";
            private final List<String> permissionsPolicyDirectives = new ArrayList<>();
            private final Map<String, String> metaTags = new LinkedHashMap<>();

            public Builder featureDetect(String jsExpr) { this.featureDetectExpression = jsExpr; return this; }
            public Builder js(String jsBody) { this.jsImplementation = jsBody; return this; }
            public Builder permissionsPolicy(String directive) {
                if (directive != null && !directive.isBlank()) this.permissionsPolicyDirectives.add(directive);
                return this;
            }
            public Builder metaTag(String name, String content) {
                if (name != null && content != null) this.metaTags.put(name, content);
                return this;
            }
            public WebSpec build() { return new WebSpec(this); }
        }
    }

    // =========================================================================
    // 2. Rust (Desktop + shared native runtime) target specification
    // =========================================================================
    public static final class RustSpec {
        public record CrateDep(String name, String version, List<String> features, String targetCfg) {}

        private final String moduleName;
        private final String rustSource;
        private final List<CrateDep> crateDependencies;
        private final List<String> featureFlags;

        private RustSpec(Builder b) {
            this.moduleName = b.moduleName;
            this.rustSource = b.rustSource != null ? b.rustSource : "";
            this.crateDependencies = Collections.unmodifiableList(new ArrayList<>(b.crateDependencies));
            this.featureFlags = Collections.unmodifiableList(new ArrayList<>(b.featureFlags));
        }

        public String getModuleName() { return moduleName; }
        public String getRustSource() { return rustSource; }
        public List<CrateDep> getCrateDependencies() { return crateDependencies; }
        public List<String> getFeatureFlags() { return featureFlags; }

        public static Builder builder(String moduleName) { return new Builder(moduleName); }

        public static final class Builder {
            private final String moduleName;
            private String rustSource = "";
            private final List<CrateDep> crateDependencies = new ArrayList<>();
            private final List<String> featureFlags = new ArrayList<>();

            private Builder(String moduleName) { this.moduleName = Objects.requireNonNull(moduleName); }

            public Builder rustSource(String src) { this.rustSource = src; return this; }
            public Builder crateDep(String name, String version, String... features) {
                this.crateDependencies.add(new CrateDep(name, version, features == null ? List.of() : List.of(features), null));
                return this;
            }
            public Builder targetCrateDep(String targetCfg, String name, String version, String... features) {
                this.crateDependencies.add(new CrateDep(name, version, features == null ? List.of() : List.of(features), targetCfg));
                return this;
            }
            public Builder featureFlag(String flag) {
                if (flag != null && !flag.isBlank()) this.featureFlags.add(flag);
                return this;
            }
            public RustSpec build() { return new RustSpec(this); }
        }
    }

    // =========================================================================
    // 3. Android target specification (Manifest, Intent Filters, Gradle, Java/JNI)
    // =========================================================================
    public static final class AndroidSpec {
        public record FeatureDecl(String name, boolean required) {}

        private final List<String> permissions;
        private final List<FeatureDecl> features;
        private final List<String> activityIntentFiltersXml;
        private final List<String> gradleDependencies;
        private final String bridgeClassName;
        private final String javaBridgeSource;

        private AndroidSpec(Builder b) {
            this.permissions = Collections.unmodifiableList(new ArrayList<>(b.permissions));
            this.features = Collections.unmodifiableList(new ArrayList<>(b.features));
            this.activityIntentFiltersXml = Collections.unmodifiableList(new ArrayList<>(b.activityIntentFiltersXml));
            this.gradleDependencies = Collections.unmodifiableList(new ArrayList<>(b.gradleDependencies));
            this.bridgeClassName = b.bridgeClassName;
            this.javaBridgeSource = b.javaBridgeSource != null ? b.javaBridgeSource : "";
        }

        public List<String> getPermissions() { return permissions; }
        public List<FeatureDecl> getFeatures() { return features; }
        public List<String> getActivityIntentFiltersXml() { return activityIntentFiltersXml; }
        public List<String> getGradleDependencies() { return gradleDependencies; }
        public String getBridgeClassName() { return bridgeClassName; }
        public String getJavaBridgeSource() { return javaBridgeSource; }

        public static Builder builder() { return new Builder(); }

        public static final class Builder {
            private final List<String> permissions = new ArrayList<>();
            private final List<FeatureDecl> features = new ArrayList<>();
            private final List<String> activityIntentFiltersXml = new ArrayList<>();
            private final List<String> gradleDependencies = new ArrayList<>();
            private String bridgeClassName;
            private String javaBridgeSource = "";

            public Builder permission(String manifestPerm) {
                if (manifestPerm != null && !manifestPerm.isBlank()) this.permissions.add(manifestPerm);
                return this;
            }
            public Builder feature(String featureName, boolean required) {
                if (featureName != null && !featureName.isBlank()) this.features.add(new FeatureDecl(featureName, required));
                return this;
            }
            public Builder intentFilterXml(String xml) {
                if (xml != null && !xml.isBlank()) this.activityIntentFiltersXml.add(xml);
                return this;
            }
            public Builder gradleDependency(String dep) {
                if (dep != null && !dep.isBlank()) this.gradleDependencies.add(dep);
                return this;
            }
            public Builder javaBridge(String className, String source) {
                this.bridgeClassName = className;
                this.javaBridgeSource = source;
                return this;
            }
            public AndroidSpec build() { return new AndroidSpec(this); }
        }
    }

    // =========================================================================
    // 4. iOS target specification (Info.plist, Entitlements, Frameworks, Swift)
    // =========================================================================
    public static final class IosSpec {
        private final Map<String, String> infoPlistStrings;
        private final List<String> urlSchemes;
        private final List<String> associatedDomains;
        private final Map<String, Object> entitlements;
        private final List<String> frameworks;
        private final String swiftFileName;
        private final String swiftBridgeSource;

        private IosSpec(Builder b) {
            this.infoPlistStrings = Collections.unmodifiableMap(new LinkedHashMap<>(b.infoPlistStrings));
            this.urlSchemes = Collections.unmodifiableList(new ArrayList<>(b.urlSchemes));
            this.associatedDomains = Collections.unmodifiableList(new ArrayList<>(b.associatedDomains));
            this.entitlements = Collections.unmodifiableMap(new LinkedHashMap<>(b.entitlements));
            this.frameworks = Collections.unmodifiableList(new ArrayList<>(b.frameworks));
            this.swiftFileName = b.swiftFileName;
            this.swiftBridgeSource = b.swiftBridgeSource != null ? b.swiftBridgeSource : "";
        }

        public Map<String, String> getInfoPlistStrings() { return infoPlistStrings; }
        public List<String> getUrlSchemes() { return urlSchemes; }
        public List<String> getAssociatedDomains() { return associatedDomains; }
        public Map<String, Object> getEntitlements() { return entitlements; }
        public List<String> getFrameworks() { return frameworks; }
        public String getSwiftFileName() { return swiftFileName; }
        public String getSwiftBridgeSource() { return swiftBridgeSource; }

        public static Builder builder() { return new Builder(); }

        public static final class Builder {
            private final Map<String, String> infoPlistStrings = new LinkedHashMap<>();
            private final List<String> urlSchemes = new ArrayList<>();
            private final List<String> associatedDomains = new ArrayList<>();
            private final Map<String, Object> entitlements = new LinkedHashMap<>();
            private final List<String> frameworks = new ArrayList<>();
            private String swiftFileName;
            private String swiftBridgeSource = "";

            public Builder infoPlist(String key, String value) {
                if (key != null && value != null) this.infoPlistStrings.put(key, value);
                return this;
            }
            public Builder urlScheme(String scheme) {
                if (scheme != null && !scheme.isBlank()) this.urlSchemes.add(scheme);
                return this;
            }
            public Builder associatedDomain(String domain) {
                if (domain != null && !domain.isBlank()) this.associatedDomains.add(domain);
                return this;
            }
            public Builder entitlement(String key, Object value) {
                if (key != null && value != null) this.entitlements.put(key, value);
                return this;
            }
            public Builder framework(String frameworkName) {
                if (frameworkName != null && !frameworkName.isBlank()) this.frameworks.add(frameworkName);
                return this;
            }
            public Builder swiftBridge(String fileName, String source) {
                this.swiftFileName = fileName;
                this.swiftBridgeSource = source;
                return this;
            }
            public IosSpec build() { return new IosSpec(this); }
        }
    }
}
