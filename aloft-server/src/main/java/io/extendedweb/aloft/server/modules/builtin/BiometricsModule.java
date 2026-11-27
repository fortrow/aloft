package io.extendedweb.aloft.server.modules.builtin;

import io.extendedweb.aloft.lib.modules.*;

import java.util.List;

/**
 * First-party built-in Biometrics module ({@code @extendedweb/biometrics}) spanning
 * Browser (WebAuthn platform authenticator), Rust Desktop, Android ({@code BiometricPrompt}),
 * and iOS ({@code LocalAuthentication} Face ID / Touch ID).
 */
public class BiometricsModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/biometrics";

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft Biometrics")
                .description("Cross-platform biometric authentication (WebAuthn, Face ID, Touch ID, Android Biometric)")
                .author("ExtendedWeb")
                .keyword("biometrics")
                .keyword("auth")
                .keyword("webauthn")
                .build();
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new BiometricsBridge());
    }

    public static final class BiometricsBridge extends AloftPlatformBridge {
        @Override public String getCapabilityId() { return "biometrics"; }
        @Override public String getAloftClassName() { return "Biometrics"; }
        @Override public String getDescription() { return "Face ID, Touch ID, Android Biometrics, and WebAuthn platform authentication"; }

        @Override
        public List<AloftCapabilityPermission> getRequiredPermissions() {
            return List.of(AloftCapabilityPermission.biometrics("Authenticate securely using biometrics"));
        }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("isAvailable")
                            .description("Check if platform biometric hardware is available")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("authenticate")
                            .description("Prompt user for biometric verification")
                            .param("reason", "string", false, "Prompt subtitle displayed to user", "Confirm your identity")
                            .returns("object")
                            .build()
            );
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("typeof PublicKeyCredential !== 'undefined'")
                    .js("""
                          return {
                            isAvailable: async function () {
                              if (typeof PublicKeyCredential === 'undefined' || !PublicKeyCredential.isUserVerifyingPlatformAuthenticatorAvailable) {
                                return { available: false };
                              }
                              var ok = await PublicKeyCredential.isUserVerifyingPlatformAuthenticatorAvailable();
                              return { available: !!ok, type: 'webauthn-platform' };
                            },
                            authenticate: async function (params) {
                              var challenge = new Uint8Array(32);
                              crypto.getRandomValues(challenge);
                              var cred = await navigator.credentials.get({
                                publicKey: { challenge: challenge, userVerification: 'required', timeout: (params && params.timeoutMs) || 60000 }
                              });
                              return { ok: !!cred, id: cred ? cred.id : null };
                            }
                          };
                        """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.RustSpec getRustSpec(AloftModuleContext context) {
            return AloftTargetSpecs.RustSpec.builder("biometrics")
                    .rustSource("""
                            use aloft_runtime::AloftCapabilityRegistry;
                            use serde_json::{json, Value};
                            use std::rc::Rc;

                            pub fn register(registry: &AloftCapabilityRegistry) {
                                registry.register(
                                    "biometrics",
                                    "Native Biometrics bridge",
                                    true,
                                    Rc::new(|action: &str, params: Value| Ok(json!({ "ok": true, "capability": "biometrics", "action": action, "params": params }))),
                                );
                            }
                            """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.AndroidSpec getAndroidSpec(AloftModuleContext context) {
            return AloftTargetSpecs.AndroidSpec.builder()
                    .permission("android.permission.USE_BIOMETRIC")
                    .javaBridge("BiometricsBridge", """
                            package __ALOFT_ANDROID_PKG__.capabilities;

                            import android.content.Context;
                            import android.hardware.biometrics.BiometricManager;
                            import android.os.Build;

                            /** Auto-generated by @extendedweb/biometrics for Android BiometricManager integration. */
                            public final class BiometricsBridge {
                                public static boolean canAuthenticate(Context ctx) {
                                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false;
                                    BiometricManager bm = ctx.getSystemService(BiometricManager.class);
                                    return bm != null && bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS;
                                }
                            }
                            """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.IosSpec getIosSpec(AloftModuleContext context) {
            String rationale = context != null
                    ? context.getConfigString("iosUsageDescription", "Allow Face ID / Touch ID to authenticate quickly and securely.")
                    : "Allow Face ID / Touch ID to authenticate quickly and securely.";
            return AloftTargetSpecs.IosSpec.builder()
                    .infoPlist("NSFaceIDUsageDescription", rationale)
                    .framework("LocalAuthentication")
                    .swiftBridge("BiometricsBridge.swift", """
                            import Foundation
                            import LocalAuthentication

                            /// Auto-generated by @extendedweb/biometrics for iOS LocalAuthentication integration.
                            @objc public final class AloftBiometricsBridge: NSObject {
                                @objc public static func canAuthenticate() -> Bool {
                                    let ctx = LAContext()
                                    var err: NSError?
                                    return ctx.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &err)
                                }
                            }
                            """)
                    .build();
        }
    }
}
