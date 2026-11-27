package io.extendedweb.aloft.server.modules.builtin;

import io.extendedweb.aloft.lib.modules.*;

import java.util.List;

/**
 * First-party built-in Notifications, Clipboard, and Share modules bundled cleanly for
 * Browser, Rust Desktop, Android, and iOS.
 */
public class NotificationsModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/notifications";

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft Notifications")
                .description("Cross-platform local & push notifications, native share sheet, and clipboard capabilities")
                .author("ExtendedWeb")
                .keyword("notifications")
                .keyword("clipboard")
                .keyword("share")
                .build();
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(
                new NotificationsBridge(),
                new ClipboardBridge(),
                new ShareBridge()
        );
    }

    public static final class NotificationsBridge extends AloftPlatformBridge {
        @Override public String getCapabilityId() { return "notifications"; }
        @Override public String getAloftClassName() { return "Notifications"; }
        @Override public String getDescription() { return "Local & push notifications across Web, Desktop, Android, and iOS"; }

        @Override
        public List<AloftCapabilityPermission> getRequiredPermissions() {
            return List.of(AloftCapabilityPermission.notifications("Deliver timely alerts and updates"));
        }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("requestPermission").description("Request OS notification permission").returns("object").build(),
                    AloftCapabilityAction.builder("show")
                            .description("Display a local notification")
                            .param("title", "string", true, "Notification title")
                            .param("body", "string", false, "Notification body text")
                            .returns("object")
                            .build()
            );
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("typeof Notification !== 'undefined'")
                    .js("""
                          return {
                            requestPermission: async function () {
                              if (typeof Notification === 'undefined') return { granted: false, status: 'unsupported' };
                              var res = await Notification.requestPermission();
                              return { granted: res === 'granted', status: res };
                            },
                            show: async function (params) {
                              var opts = params || {};
                              if (typeof Notification === 'undefined') return { ok: false, error: 'unsupported' };
                              if (Notification.permission !== 'granted') await Notification.requestPermission();
                              if (Notification.permission === 'granted') {
                                new Notification(String(opts.title || 'Aloft'), { body: String(opts.body || '') });
                                Aloft.capabilities.emit('notifications', 'shown', opts);
                                return { ok: true };
                              }
                              return { ok: false, status: Notification.permission };
                            }
                          };
                        """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.AndroidSpec getAndroidSpec(AloftModuleContext context) {
            return AloftTargetSpecs.AndroidSpec.builder()
                    .permission("android.permission.POST_NOTIFICATIONS")
                    .build();
        }

        @Override
        public AloftTargetSpecs.IosSpec getIosSpec(AloftModuleContext context) {
            return AloftTargetSpecs.IosSpec.builder()
                    .framework("UserNotifications")
                    .build();
        }
    }

    public static final class ClipboardBridge extends AloftPlatformBridge {
        @Override public String getCapabilityId() { return "clipboard"; }
        @Override public String getAloftClassName() { return "Clipboard"; }
        @Override public String getDescription() { return "Read and write system clipboard text"; }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("writeText")
                            .description("Copy text to system clipboard")
                            .param("text", "string", true, "Text to copy")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("readText")
                            .description("Read text from system clipboard")
                            .returns("object")
                            .build()
            );
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("!!(navigator.clipboard)")
                    .js("""
                          return {
                            writeText: async function (params) {
                              await navigator.clipboard.writeText(String((params && params.text) || ''));
                              return { ok: true };
                            },
                            readText: async function () {
                              var text = await navigator.clipboard.readText();
                              return { ok: true, text: text };
                            }
                          };
                        """)
                    .build();
        }
    }

    public static final class ShareBridge extends AloftPlatformBridge {
        @Override public String getCapabilityId() { return "share"; }
        @Override public String getAloftClassName() { return "Share"; }
        @Override public String getDescription() { return "Invoke native OS share sheet"; }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("share")
                            .description("Share a title, text, or URL via native share sheet")
                            .param("title", "string", false, "Share title")
                            .param("text", "string", false, "Share body")
                            .param("url", "string", false, "Share URL")
                            .returns("object")
                            .build()
            );
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("typeof navigator !== 'undefined' && typeof navigator.share === 'function'")
                    .js("""
                          return {
                            share: async function (params) {
                              var opts = params || {};
                              if (typeof navigator.share === 'function') {
                                await navigator.share({ title: opts.title, text: opts.text, url: opts.url });
                                return { ok: true, method: 'web-share' };
                              }
                              if (navigator.clipboard && opts.url) {
                                await navigator.clipboard.writeText(opts.url);
                                return { ok: true, method: 'clipboard-fallback' };
                              }
                              return { ok: false, error: 'Share API unavailable' };
                            }
                          };
                        """)
                    .build();
        }
    }
}
