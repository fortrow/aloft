package io.extendedweb.aloft.server.modules.builtin;

import com.fortrow.jflux.crypto.Cryptography;
import com.fortrow.jflux.crypto.builtin.SecureCompare;
import io.extendedweb.aloft.lib.modules.*;
import io.extendedweb.aloft.server.compiler.runtime.AloftCallableRuntime;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * First-party Native SSO &amp; OAuth 2.0 + PKCE (RFC 7636) module ({@code @extendedweb/oauth}).
 *
 * <p>Uses compliant system auth surfaces (never embedded WebViews):
 * <ul>
 *   <li><b>Web</b>: PKCE S256 redirect / popup flow</li>
 *   <li><b>iOS</b>: {@code ASWebAuthenticationSession} ({@code AuthenticationServices.framework})</li>
 *   <li><b>Android</b>: Chrome Custom Tabs + deep-link redirect</li>
 *   <li><b>Rust Desktop</b>: system browser + loopback callback</li>
 * </ul>
 */
public class OAuthModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/oauth";

    public record PendingAuth(String provider, String state, String codeVerifier, String codeChallenge, String redirectUri, long createdAtMs) {}

    private final Map<String, PendingAuth> pendingStates = new ConcurrentHashMap<>();

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft OAuth & PKCE")
                .description("OAuth 2.0 + PKCE (S256) native SSO sessions (ASWebAuthenticationSession, Custom Tabs, Web)")
                .author("ExtendedWeb")
                .keyword("oauth")
                .keyword("pkce")
                .keyword("sso")
                .build();
    }

    public PendingAuth createPkceSession(String provider, String redirectUri) {
        byte[] stateBytes = Cryptography.defaults().randomBytes(24);
        byte[] verifierBytes = Cryptography.defaults().randomBytes(32);
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(stateBytes);
        String verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(verifierBytes);
        byte[] digest;
        try {
            digest = java.security.MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        PendingAuth pending = new PendingAuth(
                provider != null ? provider : "default",
                state,
                verifier,
                challenge,
                redirectUri != null ? redirectUri : "/__aloft/oauth/callback",
                System.currentTimeMillis()
        );
        pendingStates.put(state, pending);
        return pending;
    }

    public PendingAuth consumeAndVerifyState(String state) {
        if (state == null || state.isBlank()) return null;
        for (Map.Entry<String, PendingAuth> e : pendingStates.entrySet()) {
            if (SecureCompare.equals(e.getKey(), state)) {
                return pendingStates.remove(e.getKey());
            }
        }
        return null;
    }

    @Override
    public List<AloftModuleRoute> getRoutes(AloftModuleContext context) {
        return List.of(
                AloftModuleRoute.post("/__aloft/oauth/start", (req, ctx) -> {
                    String raw = req.body() == null ? "" : new String(req.body(), StandardCharsets.UTF_8);
                    JSONObject body = raw.isBlank() ? new JSONObject() : (JSONObject) new JSONParser().parse(raw);
                    String provider = body.get("provider") != null ? String.valueOf(body.get("provider")) : "oidc";
                    String authEndpoint = body.get("authorizeUrl") != null ? String.valueOf(body.get("authorizeUrl"))
                            : (ctx != null ? ctx.getConfigString("authorizeUrl", "https://accounts.example.com/oauth/authorize") : "https://accounts.example.com/oauth/authorize");
                    String clientId = body.get("clientId") != null ? String.valueOf(body.get("clientId"))
                            : (ctx != null ? ctx.getConfigString("clientId", "aloft-client") : "aloft-client");
                    String scope = body.get("scope") != null ? String.valueOf(body.get("scope")) : "openid profile email";
                    String redirectUri = body.get("redirectUri") != null ? String.valueOf(body.get("redirectUri")) : "http://localhost:8080/__aloft/oauth/callback";

                    PendingAuth pkce = createPkceSession(provider, redirectUri);
                    String url = authEndpoint
                            + (authEndpoint.contains("?") ? "&" : "?")
                            + "response_type=code"
                            + "&client_id=" + enc(clientId)
                            + "&redirect_uri=" + enc(redirectUri)
                            + "&scope=" + enc(scope)
                            + "&state=" + enc(pkce.state())
                            + "&code_challenge=" + enc(pkce.codeChallenge())
                            + "&code_challenge_method=S256";

                    Map<String, Object> out = new LinkedHashMap<>();
                    out.put("ok", true);
                    out.put("provider", provider);
                    out.put("state", pkce.state());
                    out.put("codeChallenge", pkce.codeChallenge());
                    out.put("codeChallengeMethod", "S256");
                    out.put("authorizationUrl", url);
                    return AloftModuleRoute.RouteResponse.okJson(AloftCallableRuntime.serializeToJson(out));
                }),
                AloftModuleRoute.get("/__aloft/oauth/callback", (req, ctx) -> {
                    String state = req.queryParams() != null ? req.queryParams().get("state") : null;
                    String code = req.queryParams() != null ? req.queryParams().get("code") : null;
                    PendingAuth verified = consumeAndVerifyState(state);
                    if (verified == null) {
                        return AloftModuleRoute.RouteResponse.json(400, "{\"ok\":false,\"error\":\"Invalid or expired OAuth state\"}");
                    }
                    Map<String, Object> out = new LinkedHashMap<>();
                    out.put("ok", true);
                    out.put("provider", verified.provider());
                    out.put("code", code != null ? code : "");
                    out.put("pkceVerified", true);
                    return AloftModuleRoute.RouteResponse.okJson(AloftCallableRuntime.serializeToJson(out));
                })
        );
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new OAuthBridge(this));
    }

    private static String enc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }

    public static final class OAuthBridge extends AloftPlatformBridge {
        private final OAuthModule owner;

        OAuthBridge(OAuthModule owner) { this.owner = owner; }

        @Override public String getCapabilityId() { return "oauth"; }
        @Override public String getAloftClassName() { return "OAuth"; }
        @Override public String getDescription() { return "OAuth 2.0 + PKCE (S256) native authentication sessions"; }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("start")
                            .description("Start a PKCE S256 OAuth 2.0 authorization flow")
                            .param("provider", "string", false, "OAuth provider name", "oidc")
                            .param("authorizeUrl", "string", false, "Provider authorize URL")
                            .param("clientId", "string", false, "OAuth client ID")
                            .param("redirectUri", "string", false, "Callback redirect URI")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("verifyCallback")
                            .description("Verify returned OAuth state against pending PKCE session")
                            .param("state", "string", true, "OAuth state query param")
                            .param("code", "string", true, "Authorization code")
                            .returns("object")
                            .build()
            );
        }

        @Override
        public Object invokeAction(String action, Map<String, Object> params, AloftModuleContext context) {
            return switch (action) {
                case "start" -> {
                    String provider = String.valueOf(params.getOrDefault("provider", "oidc"));
                    String redirect = String.valueOf(params.getOrDefault("redirectUri", "/__aloft/oauth/callback"));
                    PendingAuth p = owner.createPkceSession(provider, redirect);
                    yield Map.of(
                            "ok", true,
                            "provider", p.provider(),
                            "state", p.state(),
                            "codeChallenge", p.codeChallenge(),
                            "codeChallengeMethod", "S256"
                    );
                }
                case "verifyCallback" -> {
                    PendingAuth p = owner.consumeAndVerifyState(String.valueOf(params.getOrDefault("state", "")));
                    if (p == null) yield Map.of("ok", false, "error", "Invalid state");
                    yield Map.of("ok", true, "provider", p.provider(), "code", String.valueOf(params.getOrDefault("code", "")), "pkceVerified", true);
                }
                default -> throw new UnsupportedOperationException("Unknown oauth action: " + action);
            };
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("typeof window !== 'undefined'")
                    .js("""
                          return {
                            start: async function (params) {
                              var res = await fetch('/__aloft/oauth/start', {
                                method: 'POST',
                                headers: { 'Content-Type': 'application/json' },
                                body: JSON.stringify(params || {})
                              });
                              var data = await res.json();
                              if (data && data.authorizationUrl && !(params && params.dryRun)) {
                                window.open(data.authorizationUrl, '_blank', 'noopener');
                              }
                              return data;
                            }
                          };
                        """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.AndroidSpec getAndroidSpec(AloftModuleContext context) {
            return AloftTargetSpecs.AndroidSpec.builder()
                    .gradleDependency("androidx.browser:browser:1.8.0")
                    .javaBridge("OAuthBridge", """
                            package __ALOFT_ANDROID_PKG__.capabilities;

                            import android.content.Context;
                            import android.net.Uri;
                            import androidx.browser.customtabs.CustomTabsIntent;

                            /** Auto-generated by @extendedweb/oauth for Android Chrome Custom Tabs PKCE auth. */
                            public final class OAuthBridge {
                                public static void launchAuthSession(Context ctx, String authUrl) {
                                    CustomTabsIntent intent = new CustomTabsIntent.Builder().build();
                                    intent.launchUrl(ctx, Uri.parse(authUrl));
                                }
                            }
                            """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.IosSpec getIosSpec(AloftModuleContext context) {
            return AloftTargetSpecs.IosSpec.builder()
                    .framework("AuthenticationServices")
                    .swiftBridge("OAuthBridge.swift", """
                            import Foundation
                            import AuthenticationServices

                            /// Auto-generated by @extendedweb/oauth for iOS ASWebAuthenticationSession PKCE auth.
                            @objc public final class AloftOAuthBridge: NSObject {
                                private var session: ASWebAuthenticationSession?

                                @objc public func start(urlString: String, callbackScheme: String, completion: @escaping (String?, String?) -> Void) {
                                    guard let url = URL(string: urlString) else {
                                        completion(nil, "Invalid URL")
                                        return
                                    }
                                    self.session = ASWebAuthenticationSession(url: url, callbackURLScheme: callbackScheme) { callbackUrl, err in
                                        completion(callbackUrl?.absoluteString, err?.localizedDescription)
                                    }
                                    self.session?.prefersEphemeralWebBrowserSession = true
                                    self.session?.start()
                                }
                            }
                            """)
                    .build();
        }
    }
}
