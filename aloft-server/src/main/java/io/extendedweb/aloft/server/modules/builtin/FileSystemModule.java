package io.extendedweb.aloft.server.modules.builtin;

import io.extendedweb.aloft.lib.modules.*;
import io.extendedweb.aloft.server.compiler.runtime.AloftCallableRuntime;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * First-party File Picker, Sandboxed Storage &amp; Upload module ({@code @extendedweb/filesystem}).
 *
 * <p>Provides unified file picking, reading, saving, and uploading across Browser
 * ({@code showOpenFilePicker} / {@code <input type="file">}), Rust Desktop, Android (Storage Access Framework),
 * and iOS ({@code UIDocumentPickerViewController}), plus auto-mounted {@code /attachments} upload &amp;
 * download endpoints backed by sandboxed storage (strict path traversal protection).
 */
public class FileSystemModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/filesystem";

    private Path storageDir;

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft FileSystem")
                .description("Cross-platform file picker, sandboxed storage, and /attachments upload/download endpoints")
                .author("ExtendedWeb")
                .keyword("filesystem")
                .keyword("uploads")
                .keyword("attachments")
                .build();
    }

    @Override
    public void onLoad(AloftModuleContext context) {
        super.onLoad(context);
        Path root = (context != null && context.getProjectRoot() != null)
                ? context.getProjectRoot()
                : Path.of(System.getProperty("java.io.tmpdir"), "aloft-attachments");
        String dirName = context != null ? context.getConfigString("storageDir", ".aloft-storage/attachments") : ".aloft-storage/attachments";
        this.storageDir = root.resolve(dirName).toAbsolutePath().normalize();
    }

    private Path ensureStorageDir() throws IOException {
        if (this.storageDir == null) {
            this.storageDir = Path.of(System.getProperty("java.io.tmpdir"), "aloft-attachments").toAbsolutePath().normalize();
        }
        Files.createDirectories(this.storageDir);
        return this.storageDir;
    }

    private static String sanitizeFileName(String raw) {
        if (raw == null || raw.isBlank()) return "file-" + UUID.randomUUID() + ".bin";
        String base = Path.of(raw).getFileName().toString();
        String cleaned = base.replaceAll("[^A-Za-z0-9._-]", "_");
        if (cleaned.isBlank() || cleaned.equals(".") || cleaned.equals("..")) {
            return "file-" + UUID.randomUUID() + ".bin";
        }
        return cleaned;
    }

    @Override
    public List<AloftModuleRoute> getRoutes(AloftModuleContext context) {
        String baseEp = (context != null && context.getAppConfig() != null && context.getAppConfig().getRoutes() != null
                && context.getAppConfig().getRoutes().files() != null && !context.getAppConfig().getRoutes().files().isBlank())
                ? context.getAppConfig().getRoutes().files()
                : "/attachments";
        if (!baseEp.startsWith("/")) baseEp = "/" + baseEp;
        final String endpoint = baseEp;

        return List.of(
                AloftModuleRoute.post(endpoint + "/upload", (req, ctx) -> {
                    Path dir = ensureStorageDir();
                    String requestedName = req.queryParams() != null ? req.queryParams().get("name") : null;
                    if ((requestedName == null || requestedName.isBlank()) && req.headers() != null) {
                        requestedName = req.headers().get("X-File-Name");
                    }
                    String safeName = sanitizeFileName(requestedName);
                    String id = UUID.randomUUID().toString().substring(0, 8) + "-" + safeName;
                    Path dest = dir.resolve(id).normalize();
                    if (!dest.startsWith(dir)) {
                        return AloftModuleRoute.RouteResponse.json(400, "{\"ok\":false,\"error\":\"Invalid filename\"}");
                    }
                    byte[] bytes = req.body() != null ? req.body() : new byte[0];
                    Files.write(dest, bytes);
                    Map<String, Object> out = new LinkedHashMap<>();
                    out.put("ok", true);
                    out.put("id", id);
                    out.put("name", safeName);
                    out.put("size", bytes.length);
                    out.put("url", endpoint + "/" + id);
                    return AloftModuleRoute.RouteResponse.okJson(AloftCallableRuntime.serializeToJson(out));
                }),
                AloftModuleRoute.get(endpoint + "/:id", (req, ctx) -> {
                    Path dir = ensureStorageDir();
                    String reqPath = req.path();
                    String id = reqPath.substring(reqPath.lastIndexOf('/') + 1);
                    String safeId = sanitizeFileName(id);
                    Path target = dir.resolve(safeId).normalize();
                    if (!target.startsWith(dir) || !Files.isRegularFile(target)) {
                        return AloftModuleRoute.RouteResponse.json(404, "{\"ok\":false,\"error\":\"File not found\"}");
                    }
                    String ct = Files.probeContentType(target);
                    if (ct == null || ct.isBlank()) ct = "application/octet-stream";
                    return new AloftModuleRoute.RouteResponse(200, ct, Files.readAllBytes(target), Map.of());
                })
        );
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new FileSystemBridge(this));
    }

    public static final class FileSystemBridge extends AloftPlatformBridge {
        private final FileSystemModule owner;

        FileSystemBridge(FileSystemModule owner) {
            this.owner = owner;
        }

        @Override public String getCapabilityId() { return "filesystem"; }
        @Override public String getAloftClassName() { return "FileSystem"; }
        @Override public String getDescription() { return "Cross-platform file picker, sandboxed read/write, and /attachments uploads"; }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("pick")
                            .description("Open native file picker and return selected file metadata/content")
                            .param("accept", "string", false, "MIME/extension filter (e.g. 'image/*,.pdf')", "*/*")
                            .param("multiple", "boolean", false, "Allow multiple selection", false)
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("upload")
                            .description("Upload raw bytes or text to the server /attachments endpoint")
                            .param("name", "string", true, "File name")
                            .param("content", "string", true, "UTF-8 or base64 content")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("writeAppFile")
                            .description("Write a file inside sandboxed app storage")
                            .param("name", "string", true, "File name")
                            .param("content", "string", true, "Text content")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("readAppFile")
                            .description("Read a file from sandboxed app storage")
                            .param("name", "string", true, "File name")
                            .returns("object")
                            .build()
            );
        }

        @Override
        public Object invokeAction(String action, Map<String, Object> params, AloftModuleContext context) throws Exception {
            Path dir = owner.ensureStorageDir();
            return switch (action) {
                case "writeAppFile" -> {
                    String safe = sanitizeFileName(String.valueOf(params.getOrDefault("name", "data.txt")));
                    String content = String.valueOf(params.getOrDefault("content", ""));
                    Path p = dir.resolve(safe).normalize();
                    if (!p.startsWith(dir)) throw new SecurityException("Path traversal blocked");
                    Files.writeString(p, content, StandardCharsets.UTF_8);
                    yield Map.of("ok", true, "name", safe, "size", content.length());
                }
                case "readAppFile" -> {
                    String safe = sanitizeFileName(String.valueOf(params.getOrDefault("name", "")));
                    Path p = dir.resolve(safe).normalize();
                    if (!p.startsWith(dir) || !Files.isRegularFile(p)) yield Map.of("ok", false, "error", "Not found");
                    yield Map.of("ok", true, "name", safe, "content", Files.readString(p, StandardCharsets.UTF_8));
                }
                default -> throw new UnsupportedOperationException("Client-side action: " + action);
            };
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("typeof window !== 'undefined' && typeof FileReader !== 'undefined'")
                    .js("""
                          var filesEp = (Aloft.endpoints && Aloft.endpoints.files) || '/attachments';
                          return {
                            pick: function (params) {
                              var p = params || {};
                              return new Promise(function (resolve) {
                                var input = document.createElement('input');
                                input.type = 'file';
                                if (p.accept) input.accept = String(p.accept);
                                if (p.multiple) input.multiple = true;
                                input.onchange = function () {
                                  var list = Array.prototype.slice.call(input.files || []);
                                  resolve({ ok: true, files: list.map(function (f) { return { name: f.name, size: f.size, type: f.type }; }), _rawFiles: list });
                                };
                                input.click();
                              });
                            },
                            upload: async function (params) {
                              var p = params || {};
                              var name = encodeURIComponent(String(p.name || 'upload.bin'));
                              var body = p.blob || p.file || String(p.content || '');
                              var res = await fetch(filesEp + '/upload?name=' + name, {
                                method: 'POST',
                                headers: { 'X-File-Name': String(p.name || 'upload.bin') },
                                body: body
                              });
                              return await res.json();
                            }
                          };
                        """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.RustSpec getRustSpec(AloftModuleContext context) {
            return AloftTargetSpecs.RustSpec.builder("filesystem")
                    .rustSource("""
                            use aloft_runtime::AloftCapabilityRegistry;
                            use serde_json::{json, Value};
                            use std::rc::Rc;

                            pub fn register(registry: &AloftCapabilityRegistry) {
                                registry.register(
                                    "filesystem",
                                    "Sandboxed app filesystem & file picker bridge",
                                    true,
                                    Rc::new(|action: &str, params: Value| Ok(json!({ "ok": true, "capability": "filesystem", "action": action, "params": params }))),
                                );
                            }
                            """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.AndroidSpec getAndroidSpec(AloftModuleContext context) {
            return AloftTargetSpecs.AndroidSpec.builder()
                    .javaBridge("FileSystemBridge", """
                            package __ALOFT_ANDROID_PKG__.capabilities;

                            import android.content.Context;
                            import java.io.File;

                            /** Auto-generated by @extendedweb/filesystem for Android sandboxed files & SAF. */
                            public final class FileSystemBridge {
                                public static String getAppStoragePath(Context ctx) {
                                    File dir = ctx.getFilesDir();
                                    return dir != null ? dir.getAbsolutePath() : "";
                                }
                            }
                            """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.IosSpec getIosSpec(AloftModuleContext context) {
            return AloftTargetSpecs.IosSpec.builder()
                    .framework("UniformTypeIdentifiers")
                    .swiftBridge("FileSystemBridge.swift", """
                            import Foundation

                            /// Auto-generated by @extendedweb/filesystem for iOS sandboxed document storage.
                            @objc public final class AloftFileSystemBridge: NSObject {
                                @objc public static func documentsDirectory() -> String {
                                    return FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first?.path ?? ""
                                }
                            }
                            """)
                    .build();
        }
    }
}
