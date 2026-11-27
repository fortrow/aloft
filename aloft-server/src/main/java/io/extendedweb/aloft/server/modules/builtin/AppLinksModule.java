package io.extendedweb.aloft.server.modules.builtin;

import io.extendedweb.aloft.lib.modules.*;
import io.extendedweb.aloft.server.compiler.runtime.AloftCallableRuntime;

import java.util.*;

/**
 * First-party built-in App Links / Universal Links / Deep Links module ({@code @extendedweb/applinks}).
 *
 * <p>Dynamically configured via {@code settings.json} under {@code "modules": { "@extendedweb/applinks": { "config": { ... } } }}:
 * <ul>
 *   <li>{@code domains}: list of HTTPS domains (e.g. {@code ["app.extendedweb.io"]})</li>
 *   <li>{@code scheme}: custom deep-link URL scheme (e.g. {@code "aloft"})</li>
 *   <li>{@code paths}: allowed path prefixes (e.g. {@code ["/open/*", "/invite/*"]})</li>
 *   <li>{@code appleTeamId} / {@code iosBundleId}: populates {@code /.well-known/apple-app-site-association}</li>
 *   <li>{@code androidPackage} / {@code androidSha256Fingerprints}: populates {@code /.well-known/assetlinks.json}</li>
 * </ul>
 * Automatically injects Android {@code <intent-filter android:autoVerify="true">} blocks,
 * iOS {@code CFBundleURLTypes} + {@code com.apple.developer.associated-domains} entitlements,
 * Rust deep-link routing, Web SPA router handling, and {@code /.well-known} verification endpoints!
 */
public class AppLinksModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/applinks";

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft App Links")
                .description("Universal Links (iOS), Android App Links, custom URL schemes, and /.well-known verification")
                .author("ExtendedWeb")
                .keyword("applinks")
                .keyword("deeplinks")
                .keyword("universal-links")
                .build();
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new AppLinksBridge());
    }

    @Override
    public List<AloftModuleRoute> getRoutes(AloftModuleContext context) {
        return List.of(
                AloftModuleRoute.get("/.well-known/apple-app-site-association", (req, ctx) -> {
                    String teamId = cfgStr(ctx, "appleTeamId", "TEAMID0000");
                    String bundleId = cfgStr(ctx, "iosBundleId",
                            ctx != null && ctx.getAppConfig() != null ? ctx.getAppConfig().getPkg() : "io.extendedweb.aloft");
                    List<String> paths = cfgStringList(ctx, "paths", List.of("/*"));
                    Map<String, Object> detail = new LinkedHashMap<>();
                    detail.put("appID", teamId + "." + bundleId);
                    detail.put("paths", paths);
                    Map<String, Object> applinks = new LinkedHashMap<>();
                    applinks.put("apps", List.of());
                    applinks.put("details", List.of(detail));
                    Map<String, Object> root = new LinkedHashMap<>();
                    root.put("applinks", applinks);
                    return AloftModuleRoute.RouteResponse.okJson(AloftCallableRuntime.serializeToJson(root));
                }),
                AloftModuleRoute.get("/.well-known/assetlinks.json", (req, ctx) -> {
                    String androidPkg = cfgStr(ctx, "androidPackage",
                            ctx != null && ctx.getAppConfig() != null ? ctx.getAppConfig().getPkg() : "io.extendedweb.aloft");
                    List<String> fps = cfgStringList(ctx, "androidSha256Fingerprints", List.of("00:00:00:00"));
                    Map<String, Object> target = new LinkedHashMap<>();
                    target.put("namespace", "android_app");
                    target.put("package_name", androidPkg);
                    target.put("sha256_cert_fingerprints", fps);
                    Map<String, Object> stmt = new LinkedHashMap<>();
                    stmt.put("relation", List.of("delegate_permission/common.handle_all_urls"));
                    stmt.put("target", target);
                    return AloftModuleRoute.RouteResponse.okJson(AloftCallableRuntime.serializeToJson(List.of(stmt)));
                })
        );
    }

    private static String cfgStr(AloftModuleContext ctx, String key, String def) {
        return ctx == null ? def : ctx.getConfigString(key, def);
    }

    private static List<String> cfgStringList(AloftModuleContext ctx, String key, List<String> def) {
        if (ctx == null || ctx.getConfig() == null) return def;
        Object raw = ctx.getConfig().get(key);
        if (raw instanceof List<?> list && !list.isEmpty()) {
            List<String> out = new ArrayList<>();
            for (Object item : list) {
                if (item != null && !item.toString().isBlank()) out.add(item.toString().trim());
            }
            return out.isEmpty() ? def : out;
        }
        if (raw instanceof String s && !s.isBlank()) {
            List<String> out = new ArrayList<>();
            for (String part : s.split(",")) {
                if (!part.isBlank()) out.add(part.trim());
            }
            return out.isEmpty() ? def : out;
        }
        return def;
    }

    public static final class AppLinksBridge extends AloftPlatformBridge {

        @Override public String getCapabilityId() { return "applinks"; }
        @Override public String getAloftClassName() { return "AppLinks"; }
        @Override public String getDescription() { return "Universal Links, Android App Links, custom URL schemes, and deep-link routing"; }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("buildLink")
                            .description("Construct a verified Universal / App Link URL for an in-app route")
                            .param("path", "string", true, "Target in-app route path (e.g. /invite/42)")
                            .param("domain", "string", false, "Optional domain override")
                            .returns("string")
                            .async(false)
                            .build(),
                    AloftCapabilityAction.builder("openUrl")
                            .description("Open an external URL or deep link safely")
                            .param("url", "string", true, "Target URL")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("getInitialUrl")
                            .description("Return the URL that launched the app")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("onDeepLink")
                            .description("Event stream emitted when an incoming deep link or Universal Link arrives")
                            .eventStream(true)
                            .returns("object")
                            .build()
            );
        }

        @Override
        public Object invokeAction(String action, Map<String, Object> params, AloftModuleContext context) {
            if ("buildLink".equals(action)) {
                List<String> domains = cfgStringList(context, "domains", List.of("app.extendedweb.io"));
                String domain = params != null && params.get("domain") != null
                        ? String.valueOf(params.get("domain"))
                        : domains.get(0);
                String path = params != null && params.get("path") != null
                        ? String.valueOf(params.get("path"))
                        : "/";
                if (!path.startsWith("/")) path = "/" + path;
                return "https://" + domain + path;
            }
            throw new UnsupportedOperationException("Client-side action: " + action);
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            List<String> domains = cfgStringList(context, "domains", List.of("app.extendedweb.io"));
            String primaryDomain = domains.get(0).replace("'", "\\'");
            String scheme = cfgStr(context, "scheme", "aloft").replace("'", "\\'");
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("typeof window !== 'undefined'")
                    .js("""
                          var primaryDomain = '%s';
                          var customScheme = '%s';
                          var initialUrl = window.location ? window.location.href : '';
                          return {
                            getInitialUrl: async function () { return { url: initialUrl, path: window.location ? window.location.pathname : '/' }; },
                            buildLink: function (params) {
                              var p = (params && params.path) ? String(params.path) : '/';
                              if (p.charAt(0) !== '/') p = '/' + p;
                              var dom = (params && params.domain) ? String(params.domain) : primaryDomain;
                              return 'https://' + dom + p;
                            },
                            openUrl: async function (params) {
                              var url = String((params && params.url) || '');
                              if (!url || /^\\s*javascript:/i.test(url)) throw new Error('Unsafe URL blocked');
                              if (url.indexOf(customScheme + '://') === 0) {
                                var route = '/' + url.slice((customScheme + '://').length).replace(/^\\/+/, '');
                                if (Aloft.goto) await Aloft.goto(route);
                                Aloft.capabilities.emit('applinks', 'deepLink', { url: url, route: route });
                                return { ok: true, navigated: route };
                              }
                              if (url.charAt(0) === '/' && Aloft.goto) {
                                await Aloft.goto(url);
                                return { ok: true, navigated: url };
                              }
                              window.open(url, '_blank', 'noopener,noreferrer');
                              return { ok: true, opened: url };
                            }
                          };
                        """.formatted(primaryDomain, scheme))
                    .build();
        }

        @Override
        public AloftTargetSpecs.RustSpec getRustSpec(AloftModuleContext context) {
            List<String> domains = cfgStringList(context, "domains", List.of("app.extendedweb.io"));
            String primaryDomain = domains.get(0).replace("\"", "\\\"");
            return AloftTargetSpecs.RustSpec.builder("applinks")
                    .rustSource("""
                            use aloft_runtime::AloftCapabilityRegistry;
                            use serde_json::{json, Value};
                            use std::rc::Rc;

                            pub fn register(registry: &AloftCapabilityRegistry) {
                                let reg_clone = registry.clone();
                                registry.register(
                                    "applinks",
                                    "Configured App Links & Universal Links router",
                                    true,
                                    Rc::new(move |action: &str, params: Value| match action {
                                        "buildLink" => {
                                            let path = params.get("path").and_then(|v| v.as_str()).unwrap_or("/");
                                            let domain = params.get("domain").and_then(|v| v.as_str()).unwrap_or("%s");
                                            let clean = if path.starts_with('/') { path.to_string() } else { format!("/{}", path) };
                                            Ok(json!({ "url": format!("https://{}{}", domain, clean) }))
                                        }
                                        "handleIncoming" => {
                                            let url = params.get("url").and_then(|v| v.as_str()).unwrap_or("");
                                            let route = reg_clone.handle_incoming_deep_link(url);
                                            Ok(json!({ "ok": true, "route": route }))
                                        }
                                        _ => Ok(json!({ "ok": true, "action": action, "params": params })),
                                    }),
                                );
                            }
                            """.formatted(primaryDomain))
                    .build();
        }

        @Override
        public AloftTargetSpecs.AndroidSpec getAndroidSpec(AloftModuleContext context) {
            List<String> domains = cfgStringList(context, "domains", List.of("app.extendedweb.io"));
            String scheme = cfgStr(context, "scheme", "aloft");
            AloftTargetSpecs.AndroidSpec.Builder b = AloftTargetSpecs.AndroidSpec.builder();
            for (String domain : domains) {
                b.intentFilterXml("""
                        <intent-filter android:autoVerify="true">
                            <action android:name="android.intent.action.VIEW" />
                            <category android:name="android.intent.category.DEFAULT" />
                            <category android:name="android.intent.category.BROWSABLE" />
                            <data android:scheme="https" android:host="%s" />
                        </intent-filter>""".formatted(domain));
            }
            if (!scheme.isBlank()) {
                b.intentFilterXml("""
                        <intent-filter>
                            <action android:name="android.intent.action.VIEW" />
                            <category android:name="android.intent.category.DEFAULT" />
                            <category android:name="android.intent.category.BROWSABLE" />
                            <data android:scheme="%s" />
                        </intent-filter>""".formatted(scheme));
            }
            b.javaBridge("AppLinksBridge", """
                    package __ALOFT_ANDROID_PKG__.capabilities;

                    import android.app.Activity;
                    import android.content.Intent;
                    import android.net.Uri;

                    /** Auto-generated by @extendedweb/applinks for Android App Links & custom URL schemes. */
                    public final class AppLinksBridge {
                        public static String extractInitialUrl(Activity activity) {
                            if (activity == null) return null;
                            Intent intent = activity.getIntent();
                            Uri data = intent != null ? intent.getData() : null;
                            return data != null ? data.toString() : null;
                        }

                        public static void openUrl(Activity activity, String url) {
                            if (activity == null || url == null || url.isBlank()) return;
                            Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                            activity.startActivity(view);
                        }
                    }
                    """);
            return b.build();
        }

        @Override
        public AloftTargetSpecs.IosSpec getIosSpec(AloftModuleContext context) {
            List<String> domains = cfgStringList(context, "domains", List.of("app.extendedweb.io"));
            String scheme = cfgStr(context, "scheme", "aloft");
            AloftTargetSpecs.IosSpec.Builder b = AloftTargetSpecs.IosSpec.builder()
                    .framework("Foundation")
                    .framework("UIKit");
            if (!scheme.isBlank()) b.urlScheme(scheme);
            for (String d : domains) b.associatedDomain("applinks:" + d);
            b.swiftBridge("AppLinksBridge.swift", """
                    import Foundation
                    import UIKit

                    /// Auto-generated by @extendedweb/applinks for iOS Universal Links & URL schemes.
                    @objc public final class AloftAppLinksBridge: NSObject {
                        @objc public static var lastIncomingUrl: String? = nil

                        @objc public static func handleUserActivity(_ userActivity: NSUserActivity) -> String? {
                            guard userActivity.activityType == NSUserActivityTypeBrowsingWeb,
                                  let url = userActivity.webpageURL?.absoluteString else { return nil }
                            lastIncomingUrl = url
                            return url
                        }

                        @objc public static func openUrl(_ urlString: String) {
                            guard let url = URL(string: urlString) else { return }
                            DispatchQueue.main.async {
                                UIApplication.shared.open(url, options: [:], completionHandler: nil)
                            }
                        }
                    }
                    """);
            return b.build();
        }
    }
}
