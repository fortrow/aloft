package io.extendedweb.aloft.lib.modules;

import java.util.*;

/**
 * Describes a single callable action or event stream exposed by an {@link AloftPlatformBridge}
 * across Browser (Web), Rust Desktop, Android, iOS, and Server runtimes.
 */
public final class AloftCapabilityAction {

    public record ParamSpec(String name, String type, boolean required, String description, Object defaultValue) {}

    private final String name;
    private final String description;
    private final String returnType;
    private final boolean async;
    private final boolean eventStream;
    private final List<ParamSpec> params;

    private AloftCapabilityAction(Builder b) {
        this.name = Objects.requireNonNull(b.name, "action name");
        this.description = b.description != null ? b.description : "";
        this.returnType = b.returnType != null ? b.returnType : "any";
        this.async = b.async;
        this.eventStream = b.eventStream;
        this.params = Collections.unmodifiableList(new ArrayList<>(b.params));
    }

    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getReturnType() { return returnType; }
    public boolean isAsync() { return async; }
    public boolean isEventStream() { return eventStream; }
    public List<ParamSpec> getParams() { return params; }

    public Map<String, Object> toSchemaMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("description", description);
        m.put("returnType", returnType);
        m.put("async", async);
        m.put("eventStream", eventStream);
        List<Map<String, Object>> ps = new ArrayList<>();
        for (ParamSpec p : params) {
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("name", p.name());
            pm.put("type", p.type());
            pm.put("required", p.required());
            if (p.description() != null && !p.description().isBlank()) pm.put("description", p.description());
            if (p.defaultValue() != null) pm.put("default", p.defaultValue());
            ps.add(pm);
        }
        m.put("params", ps);
        return m;
    }

    public static Builder builder(String name) {
        return new Builder(name);
    }

    public static final class Builder {
        private final String name;
        private String description = "";
        private String returnType = "object";
        private boolean async = true;
        private boolean eventStream = false;
        private final List<ParamSpec> params = new ArrayList<>();

        private Builder(String name) { this.name = name; }

        public Builder description(String description) { this.description = description; return this; }
        public Builder returns(String returnType) { this.returnType = returnType; return this; }
        public Builder async(boolean async) { this.async = async; return this; }
        public Builder eventStream(boolean eventStream) { this.eventStream = eventStream; return this; }
        public Builder param(String name, String type, boolean required, String description) {
            this.params.add(new ParamSpec(name, type, required, description, null));
            return this;
        }
        public Builder param(String name, String type, boolean required, String description, Object defaultValue) {
            this.params.add(new ParamSpec(name, type, required, description, defaultValue));
            return this;
        }

        public AloftCapabilityAction build() { return new AloftCapabilityAction(this); }
    }
}
