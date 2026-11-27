package io.extendedweb.aloft.lib.modules;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Declares an OS / browser capability permission required by a module's {@link AloftPlatformBridge}
 * (for example Bluetooth scanning, camera capture, biometrics, or geolocation).
 *
 * <p>Build targets translate these declarations automatically into Android {@code AndroidManifest.xml}
 * {@code <uses-permission>} entries, iOS {@code Info.plist} usage descriptions, and Web Permissions API prompts.
 */
public final class AloftCapabilityPermission {

    private final String id;
    private final String rationale;
    private final boolean required;
    private final Map<AloftPlatformTarget, String> platformKeys;

    private AloftCapabilityPermission(Builder builder) {
        this.id = Objects.requireNonNull(builder.id, "permission id");
        this.rationale = builder.rationale != null ? builder.rationale : "";
        this.required = builder.required;
        this.platformKeys = Collections.unmodifiableMap(new EnumMap<>(builder.platformKeys));
    }

    public String getId() { return id; }
    public String getRationale() { return rationale; }
    public boolean isRequired() { return required; }
    public Map<AloftPlatformTarget, String> getPlatformKeys() { return platformKeys; }
    public String getPlatformKey(AloftPlatformTarget target) { return platformKeys.get(target); }

    public static Builder builder(String id) {
        return new Builder(id);
    }

    public static AloftCapabilityPermission camera(String rationale) {
        return builder("camera")
                .rationale(rationale)
                .android("android.permission.CAMERA")
                .ios("NSCameraUsageDescription")
                .web("camera")
                .build();
    }

    public static AloftCapabilityPermission bluetooth(String rationale) {
        return builder("bluetooth")
                .rationale(rationale)
                .android("android.permission.BLUETOOTH_CONNECT")
                .ios("NSBluetoothAlwaysUsageDescription")
                .web("bluetooth")
                .build();
    }

    public static AloftCapabilityPermission location(String rationale) {
        return builder("location")
                .rationale(rationale)
                .android("android.permission.ACCESS_FINE_LOCATION")
                .ios("NSLocationWhenInUseUsageDescription")
                .web("geolocation")
                .build();
    }

    public static AloftCapabilityPermission biometrics(String rationale) {
        return builder("biometrics")
                .rationale(rationale)
                .android("android.permission.USE_BIOMETRIC")
                .ios("NSFaceIDUsageDescription")
                .web("publickey-credentials-get")
                .build();
    }

    public static AloftCapabilityPermission notifications(String rationale) {
        return builder("notifications")
                .rationale(rationale)
                .android("android.permission.POST_NOTIFICATIONS")
                .ios("NSUserNotificationsUsageDescription")
                .web("notifications")
                .build();
    }

    public static final class Builder {
        private final String id;
        private String rationale = "";
        private boolean required = true;
        private final EnumMap<AloftPlatformTarget, String> platformKeys = new EnumMap<>(AloftPlatformTarget.class);

        private Builder(String id) {
            this.id = id;
        }

        public Builder rationale(String rationale) { this.rationale = rationale; return this; }
        public Builder required(boolean required) { this.required = required; return this; }
        public Builder platformKey(AloftPlatformTarget target, String key) {
            if (target != null && key != null && !key.isBlank()) this.platformKeys.put(target, key);
            return this;
        }
        public Builder android(String manifestPermission) { return platformKey(AloftPlatformTarget.ANDROID, manifestPermission); }
        public Builder ios(String infoPlistKey) { return platformKey(AloftPlatformTarget.IOS, infoPlistKey); }
        public Builder web(String permissionName) { return platformKey(AloftPlatformTarget.WEB, permissionName); }
        public Builder desktop(String capabilityKey) { return platformKey(AloftPlatformTarget.DESKTOP, capabilityKey); }

        public AloftCapabilityPermission build() {
            return new AloftCapabilityPermission(this);
        }
    }
}
