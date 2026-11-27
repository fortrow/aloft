package io.extendedweb.aloft.lib;

public enum AloftElementListeners {
    ON_CLICK,
    ON_DOUBLE_CLICK,
    ON_CHANGE,
    ON_INPUT,
    ON_SUBMIT,
    ON_FOCUS,
    ON_BLUR,
    ON_KEY_DOWN,
    ON_KEY_UP,
    ON_MOUSE_ENTER,
    ON_MOUSE_LEAVE,
    ON_LOAD,
    ON_ERROR;

    public static AloftElementListeners fromName(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String normalized = raw.trim().replace('-', '_').toUpperCase();
        if (!normalized.startsWith("ON_")) {
            String withPrefix = "ON_" + normalized;
            for (AloftElementListeners l : values()) {
                if (l.name().equals(withPrefix)) return l;
            }
        }
        for (AloftElementListeners l : values()) {
            if (l.name().equals(normalized)) return l;
        }
        return null;
    }
}
