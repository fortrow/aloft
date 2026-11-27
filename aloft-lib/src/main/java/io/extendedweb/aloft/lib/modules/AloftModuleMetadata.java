package io.extendedweb.aloft.lib.modules;

import org.json.simple.JSONArray;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Immutable manifest describing an Aloft module or community package (corresponds to {@code aloft-module.json}).
 *
 * <p>A package may contain Java extensions ({@link #getEntryClass()}), bundled {@code .aloft} source files
 * (community classes, components, elements, models, themes), static/dynamic client JS &amp; CSS, or any combination.
 */
public final class AloftModuleMetadata {

    private final String id;
    private final String name;
    private final String version;
    private final String description;
    private final String author;
    private final String license;
    private final String homepage;
    private final String repository;
    private final String entryClass;
    private final String aloftRoot;
    private final Set<AloftPlatformTarget> targets;
    private final Map<String, String> dependencies;
    private final List<String> keywords;

    private AloftModuleMetadata(Builder b) {
        this.id = Objects.requireNonNull(b.id, "module id");
        this.name = (b.name != null && !b.name.isBlank()) ? b.name : b.id;
        this.version = (b.version != null && !b.version.isBlank()) ? b.version : "0.1.0";
        this.description = b.description != null ? b.description : "";
        this.author = b.author != null ? b.author : "";
        this.license = b.license != null ? b.license : "MIT";
        this.homepage = b.homepage != null ? b.homepage : "";
        this.repository = b.repository != null ? b.repository : "";
        this.entryClass = b.entryClass != null ? b.entryClass : "";
        this.aloftRoot = (b.aloftRoot != null && !b.aloftRoot.isBlank()) ? b.aloftRoot : "aloft";
        this.targets = b.targets.isEmpty()
                ? Collections.unmodifiableSet(EnumSet.allOf(AloftPlatformTarget.class))
                : Collections.unmodifiableSet(EnumSet.copyOf(b.targets));
        this.dependencies = Collections.unmodifiableMap(new LinkedHashMap<>(b.dependencies));
        this.keywords = Collections.unmodifiableList(new ArrayList<>(b.keywords));
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getVersion() { return version; }
    public String getDescription() { return description; }
    public String getAuthor() { return author; }
    public String getLicense() { return license; }
    public String getHomepage() { return homepage; }
    public String getRepository() { return repository; }
    public String getEntryClass() { return entryClass; }
    public String getAloftRoot() { return aloftRoot; }
    public Set<AloftPlatformTarget> getTargets() { return targets; }
    public Map<String, String> getDependencies() { return dependencies; }
    public List<String> getKeywords() { return keywords; }

    public boolean supportsTarget(AloftPlatformTarget target) {
        return target != null && targets.contains(target);
    }

    public static Builder builder(String id, String version) {
        return new Builder(id, version);
    }

    public static AloftModuleMetadata fromJsonFile(Path jsonPath) throws IOException {
        try (Reader reader = Files.newBufferedReader(jsonPath, StandardCharsets.UTF_8)) {
            return fromJson(reader);
        }
    }

    public static AloftModuleMetadata fromJsonStream(InputStream in) throws IOException {
        try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return fromJson(reader);
        }
    }

    public static AloftModuleMetadata fromJson(Reader reader) throws IOException {
        try {
            Object parsed = new JSONParser().parse(reader);
            if (!(parsed instanceof JSONObject obj)) {
                throw new IOException("aloft-module.json must be a JSON object");
            }
            return fromJsonObject(obj);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Failed to parse aloft-module.json: " + e.getMessage(), e);
        }
    }

    public static AloftModuleMetadata fromJsonObject(JSONObject obj) {
        String id = str(obj, "id");
        if (id == null || id.isBlank()) id = str(obj, "name");
        if (id == null || id.isBlank()) throw new IllegalArgumentException("aloft-module.json requires 'id' or 'name'");
        String version = str(obj, "version");
        Builder b = builder(id, version != null ? version : "0.1.0")
                .name(str(obj, "name"))
                .description(str(obj, "description"))
                .author(str(obj, "author"))
                .license(str(obj, "license"))
                .homepage(str(obj, "homepage"))
                .repository(str(obj, "repository"))
                .entryClass(str(obj, "entryClass"))
                .aloftRoot(str(obj, "aloftRoot"));

        if (obj.get("targets") instanceof JSONArray arr) {
            for (Object item : arr) {
                if (item != null) {
                    AloftPlatformTarget t = AloftPlatformTarget.fromId(item.toString());
                    if (t != null) b.target(t);
                }
            }
        }
        if (obj.get("dependencies") instanceof JSONObject deps) {
            for (Object k : deps.keySet()) {
                Object v = deps.get(k);
                if (k != null && v != null) b.dependency(k.toString(), v.toString());
            }
        }
        if (obj.get("keywords") instanceof JSONArray kws) {
            for (Object item : kws) {
                if (item != null) b.keyword(item.toString());
            }
        }
        return b.build();
    }

    private static String str(JSONObject obj, String key) {
        Object v = obj.get(key);
        return v == null ? null : v.toString();
    }

    public static final class Builder {
        private final String id;
        private final String version;
        private String name;
        private String description = "";
        private String author = "";
        private String license = "MIT";
        private String homepage = "";
        private String repository = "";
        private String entryClass = "";
        private String aloftRoot = "aloft";
        private final EnumSet<AloftPlatformTarget> targets = EnumSet.noneOf(AloftPlatformTarget.class);
        private final Map<String, String> dependencies = new LinkedHashMap<>();
        private final List<String> keywords = new ArrayList<>();

        private Builder(String id, String version) {
            this.id = id;
            this.version = version;
        }

        public Builder name(String name) { this.name = name; return this; }
        public Builder description(String description) { this.description = description; return this; }
        public Builder author(String author) { this.author = author; return this; }
        public Builder license(String license) { this.license = license; return this; }
        public Builder homepage(String homepage) { this.homepage = homepage; return this; }
        public Builder repository(String repository) { this.repository = repository; return this; }
        public Builder entryClass(String entryClass) { this.entryClass = entryClass; return this; }
        public Builder aloftRoot(String aloftRoot) { this.aloftRoot = aloftRoot; return this; }
        public Builder target(AloftPlatformTarget target) { if (target != null) this.targets.add(target); return this; }
        public Builder targets(AloftPlatformTarget... targets) {
            if (targets != null) for (AloftPlatformTarget t : targets) target(t);
            return this;
        }
        public Builder dependency(String moduleId, String versionRange) {
            if (moduleId != null && versionRange != null) this.dependencies.put(moduleId, versionRange);
            return this;
        }
        public Builder keyword(String kw) { if (kw != null && !kw.isBlank()) this.keywords.add(kw); return this; }

        public AloftModuleMetadata build() {
            return new AloftModuleMetadata(this);
        }
    }
}
