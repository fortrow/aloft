package io.extendedweb.aloft.lib.modules;

/**
 * Target runtimes supported by an Aloft module or {@link AloftPlatformBridge}.
 */
public enum AloftPlatformTarget {
    WEB("web"),
    SERVER("server"),
    DESKTOP("desktop"),
    ANDROID("android"),
    IOS("ios");

    private final String id;

    AloftPlatformTarget(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    public static AloftPlatformTarget fromId(String id) {
        if (id == null) return null;
        String norm = id.trim().toLowerCase();
        for (AloftPlatformTarget t : values()) {
            if (t.id.equals(norm)) return t;
        }
        return null;
    }
}
