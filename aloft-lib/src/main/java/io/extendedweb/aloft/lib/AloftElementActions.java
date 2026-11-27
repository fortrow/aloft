package io.extendedweb.aloft.lib;

public enum AloftElementActions {
    FOCUS,
    BLUR,
    CLICK,
    SUBMIT,
    RESET,
    SHOW,
    HIDE,
    TOGGLE,
    ENABLE,
    DISABLE,
    SET_VALUE,
    CLEAR,
    SCROLL_INTO_VIEW;

    public static AloftElementActions fromName(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String normalized = raw.trim().replace('-', '_').toUpperCase();
        for (AloftElementActions a : values()) {
            if (a.name().equals(normalized)) return a;
        }
        return null;
    }
}
