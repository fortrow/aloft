package io.extendedweb.aloft.server.modules.builtin;

import com.fortrow.jflux.crypto.Cryptography;
import com.fortrow.jflux.crypto.builtin.AES;
import com.fortrow.jflux.crypto.builtin.HKDF;
import io.extendedweb.aloft.lib.modules.*;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * First-party Secure Storage module ({@code @extendedweb/secure-storage}) providing encrypted
 * credential/token storage backed by JFlux {@code AES-256-GCM} on JVM, WebCrypto {@code AES-GCM}
 * on Browser, {@code SecretText} on Rust Desktop, Android KeyStore on Android, and iOS Keychain
 * ({@code Security.framework}) on iOS.
 */
public class SecureStorageModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/secure-storage";

    private final byte[] masterKey;
    private final Map<String, byte[]> encryptedVault = new ConcurrentHashMap<>();

    public SecureStorageModule() {
        byte[] seed = Cryptography.defaults().randomBytes(32);
        this.masterKey = HKDF.deriveKey(seed, "aloft-secure-storage".getBytes(StandardCharsets.UTF_8),
                "vault-key-v1".getBytes(StandardCharsets.UTF_8), 32);
    }

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft Secure Storage")
                .description("OS-backed encrypted secret & token vault (Keychain, Keystore, JFlux AES-GCM, WebCrypto)")
                .author("ExtendedWeb")
                .keyword("security")
                .keyword("keychain")
                .keyword("keystore")
                .build();
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new SecureStorageBridge(masterKey, encryptedVault));
    }

    public static final class SecureStorageBridge extends AloftPlatformBridge {
        private final byte[] masterKey;
        private final Map<String, byte[]> vault;

        SecureStorageBridge(byte[] masterKey, Map<String, byte[]> vault) {
            this.masterKey = masterKey;
            this.vault = vault;
        }

        @Override public String getCapabilityId() { return "secure-storage"; }
        @Override public String getAloftClassName() { return "SecureStorage"; }
        @Override public String getDescription() { return "Encrypted secret storage backed by OS Keychain / Keystore / JFlux AES-GCM"; }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("set")
                            .description("Encrypt and store a secret value under a key")
                            .param("key", "string", true, "Secret key")
                            .param("value", "string", true, "Secret plaintext value")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("get")
                            .description("Decrypt and read a stored secret value")
                            .param("key", "string", true, "Secret key")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("remove")
                            .description("Delete a stored secret key")
                            .param("key", "string", true, "Secret key")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("clear")
                            .description("Wipe all stored secrets")
                            .returns("object")
                            .build()
            );
        }

        @Override
        public Object invokeAction(String action, Map<String, Object> params, AloftModuleContext context) {
            return switch (action) {
                case "set" -> {
                    String key = String.valueOf(params.getOrDefault("key", "")).trim();
                    String val = String.valueOf(params.getOrDefault("value", ""));
                    byte[] iv = Cryptography.defaults().randomBytes(12);
                    byte[] aad = key.getBytes(StandardCharsets.UTF_8);
                    byte[] ct = AES.gcm(val.getBytes(StandardCharsets.UTF_8), masterKey, iv, aad, true);
                    byte[] packed = new byte[12 + ct.length];
                    System.arraycopy(iv, 0, packed, 0, 12);
                    System.arraycopy(ct, 0, packed, 12, ct.length);
                    vault.put(key, packed);
                    yield Map.of("ok", true, "key", key);
                }
                case "get" -> {
                    String key = String.valueOf(params.getOrDefault("key", "")).trim();
                    byte[] packed = vault.get(key);
                    if (packed == null || packed.length <= 12) yield Map.of("ok", false, "found", false);
                    byte[] iv = Arrays.copyOfRange(packed, 0, 12);
                    byte[] ct = Arrays.copyOfRange(packed, 12, packed.length);
                    byte[] pt = AES.gcm(ct, masterKey, iv, key.getBytes(StandardCharsets.UTF_8), false);
                    yield Map.of("ok", true, "found", true, "value", new String(pt, StandardCharsets.UTF_8));
                }
                case "remove" -> {
                    String key = String.valueOf(params.getOrDefault("key", "")).trim();
                    boolean removed = vault.remove(key) != null;
                    yield Map.of("ok", true, "removed", removed);
                }
                case "clear" -> {
                    vault.clear();
                    yield Map.of("ok", true);
                }
                default -> throw new UnsupportedOperationException("Unknown secure-storage action: " + action);
            };
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("typeof crypto !== 'undefined' && !!crypto.subtle")
                    .js("""
                          var memKey = null;
                          var store = new Map();
                          async function getKey() {
                            if (memKey) return memKey;
                            memKey = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt']);
                            return memKey;
                          }
                          return {
                            set: async function (params) {
                              var k = String((params && params.key) || '');
                              var v = String((params && params.value) || '');
                              var iv = crypto.getRandomValues(new Uint8Array(12));
                              var key = await getKey();
                              var ct = await crypto.subtle.encrypt({ name: 'AES-GCM', iv: iv }, key, new TextEncoder().encode(v));
                              store.set(k, { iv: iv, ct: new Uint8Array(ct) });
                              return { ok: true, key: k };
                            },
                            get: async function (params) {
                              var k = String((params && params.key) || '');
                              var entry = store.get(k);
                              if (!entry) return { ok: false, found: false, value: null };
                              var key = await getKey();
                              var pt = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: entry.iv }, key, entry.ct);
                              return { ok: true, found: true, value: new TextDecoder().decode(pt) };
                            },
                            remove: async function (params) {
                              var k = String((params && params.key) || '');
                              return { ok: true, removed: store.delete(k) };
                            },
                            clear: async function () {
                              store.clear();
                              return { ok: true };
                            }
                          };
                        """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.RustSpec getRustSpec(AloftModuleContext context) {
            return AloftTargetSpecs.RustSpec.builder("secure_storage")
                    .rustSource("""
                            use aloft_runtime::{AloftCapabilityRegistry, SecretText};
                            use serde_json::{json, Value};
                            use std::cell::RefCell;
                            use std::collections::BTreeMap;
                            use std::rc::Rc;

                            pub fn register(registry: &AloftCapabilityRegistry) {
                                let vault: Rc<RefCell<BTreeMap<String, SecretText>>> = Rc::new(RefCell::new(BTreeMap::new()));
                                registry.register(
                                    "secure-storage",
                                    "Zeroizing SecretText-backed native secret vault",
                                    true,
                                    Rc::new(move |action: &str, params: Value| match action {
                                        "set" => {
                                            let k = params.get("key").and_then(|v| v.as_str()).unwrap_or("").to_string();
                                            let v = params.get("value").and_then(|v| v.as_str()).unwrap_or("");
                                            vault.borrow_mut().insert(k.clone(), SecretText::new(v.to_string()));
                                            Ok(json!({ "ok": true, "key": k }))
                                        }
                                        "get" => {
                                            let k = params.get("key").and_then(|v| v.as_str()).unwrap_or("");
                                            match vault.borrow().get(k) {
                                                Some(sec) => Ok(json!({ "ok": true, "found": true, "value": sec.as_str() })),
                                                None => Ok(json!({ "ok": false, "found": false })),
                                            }
                                        }
                                        "remove" => {
                                            let k = params.get("key").and_then(|v| v.as_str()).unwrap_or("");
                                            let removed = vault.borrow_mut().remove(k).is_some();
                                            Ok(json!({ "ok": true, "removed": removed }))
                                        }
                                        "clear" => {
                                            vault.borrow_mut().clear();
                                            Ok(json!({ "ok": true }))
                                        }
                                        _ => Err(format!("Unsupported secure-storage action: {}", action)),
                                    }),
                                );
                            }
                            """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.AndroidSpec getAndroidSpec(AloftModuleContext context) {
            return AloftTargetSpecs.AndroidSpec.builder()
                    .javaBridge("SecureStorageBridge", """
                            package __ALOFT_ANDROID_PKG__.capabilities;

                            import android.security.keystore.KeyGenParameterSpec;
                            import android.security.keystore.KeyProperties;
                            import java.security.KeyStore;
                            import javax.crypto.KeyGenerator;
                            import javax.crypto.SecretKey;

                            /** Auto-generated by @extendedweb/secure-storage for AndroidKeyStore AES-256-GCM integration. */
                            public final class SecureStorageBridge {
                                public static SecretKey getOrCreateKey(String alias) throws Exception {
                                    KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
                                    ks.load(null);
                                    if (ks.containsAlias(alias)) {
                                        return (SecretKey) ks.getKey(alias, null);
                                    }
                                    KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
                                    kg.init(new KeyGenParameterSpec.Builder(alias,
                                            KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                                            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                                            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                                            .setKeySize(256)
                                            .build());
                                    return kg.generateKey();
                                }
                            }
                            """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.IosSpec getIosSpec(AloftModuleContext context) {
            return AloftTargetSpecs.IosSpec.builder()
                    .framework("Security")
                    .swiftBridge("SecureStorageBridge.swift", """
                            import Foundation
                            import Security

                            /// Auto-generated by @extendedweb/secure-storage for iOS Keychain integration.
                            @objc public final class AloftSecureStorageBridge: NSObject {
                                @objc public static func set(key: String, value: String) -> Bool {
                                    guard let data = value.data(using: .utf8) else { return false }
                                    let query: [String: Any] = [
                                        kSecClass as String: kSecClassGenericPassword,
                                        kSecAttrAccount as String: key,
                                        kSecValueData as String: data
                                    ]
                                    SecItemDelete(query as CFDictionary)
                                    return SecItemAdd(query as CFDictionary, nil) == errSecSuccess
                                }

                                @objc public static func get(key: String) -> String? {
                                    let query: [String: Any] = [
                                        kSecClass as String: kSecClassGenericPassword,
                                        kSecAttrAccount as String: key,
                                        kSecReturnData as String: true,
                                        kSecMatchLimit as String: kSecMatchLimitOne
                                    ]
                                    var result: AnyObject?
                                    guard SecItemCopyMatching(query as CFDictionary, &result) == errSecSuccess,
                                          let data = result as? Data else { return nil }
                                    return String(data: data, encoding: .utf8)
                                }
                            }
                            """)
                    .build();
        }
    }
}
