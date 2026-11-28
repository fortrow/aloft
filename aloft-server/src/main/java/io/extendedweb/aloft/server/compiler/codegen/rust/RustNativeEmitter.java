package io.extendedweb.aloft.server.compiler.codegen.rust;

import io.extendedweb.aloft.lib.application.config.BuildConfig;
import io.extendedweb.aloft.lib.http.supporting.Route;
import io.extendedweb.aloft.lib.modules.*;
import io.extendedweb.aloft.server.compiler.codegen.AloftTargetEmitter;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ClassAloftObject;
import io.extendedweb.aloft.server.compiler.ir.AloftAppIR;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Unified Rust cross-compilation target emitter for ALL native platforms:
 * <ul>
 *   <li><b>Desktop</b>: Windows ({@code .exe}), Linux ({@code AppImage}, {@code .deb}, {@code .rpm}), macOS ({@code .app}/{@code .dmg})</li>
 *   <li><b>Mobile</b>: Android ({@code cargo-ndk} {@code .so} — zero Material / zero AppCompat) &amp; iOS ({@code .xcframework})</li>
 * </ul>
 * Powered by {@code aloft-runtime} ({@code taffy} W3C Flexbox/Grid + {@code cosmic-text} HarfBuzz/Swash selectable text +
 * {@code tiny-skia} anti-aliased vector controls &amp; SVG icons + {@code winit}/{@code softbuffer}) with built-in
 * memory safety ({@code #![forbid(unsafe_code)]}), TLS 1.3 ({@code rustls}), secret zeroization, and hardened release binaries.
 */
public final class RustNativeEmitter implements AloftTargetEmitter {

    @Override
    public String targetName() {
        return "native";
    }

    @Override
    public List<Path> emit(AloftAppIR ir, Path outDir) throws IOException {
        List<Path> written = new ArrayList<>();
        Files.createDirectories(outDir);

        BuildConfig bc = ir.getBuildConfig();
        BuildConfig.DesktopTargetConfig desk = bc.getDesktop();
        BuildConfig.AndroidTargetConfig andr = bc.getAndroid();
        BuildConfig.IosTargetConfig ios = bc.getIos();
        String slug = slug(ir.getProjectId());
        String crateName = slug.replace('-', '_');
        Path runtimePath = locateRustRuntimeDir();

        // 1. Hardened Cargo.toml + .cargo/config.toml (cross-compilation + RELRO/PIE/NX/ASLR)
        written.add(write(outDir.resolve("Cargo.toml"), buildCargoToml(ir, crateName, runtimePath)));
        written.add(write(outDir.resolve(".cargo/config.toml"), buildCargoConfigToml()));

        // 2. Compiled universal classes
        Path classesDir = outDir.resolve("src/classes");
        Files.createDirectories(classesDir);
        StringBuilder classesMod = new StringBuilder("#![allow(dead_code, unused_imports)]\n");
        for (ClassAloftObject clazz : ir.getFrontendClasses()) {
            String modName = RustUiTreeEmitter.snake(clazz.getName());
            written.add(write(classesDir.resolve(modName + ".rs"), RustAstEmitter.emitUniversalClass(clazz)));
            classesMod.append("pub mod ").append(modName).append(";\n");
            classesMod.append("pub use ").append(modName).append("::").append(clazz.getName()).append(";\n");
        }
        written.add(write(classesDir.resolve("mod.rs"), classesMod.toString()));

        // 3. Compiled UI Components & Pages
        Path uiDir = outDir.resolve("src/ui");
        Files.createDirectories(uiDir);
        StringBuilder uiMod = new StringBuilder("#![allow(dead_code)]\n");
        for (AloftAppIR.ComponentIR comp : ir.getComponents().values()) {
            String modName = RustUiTreeEmitter.snake(comp.getName());
            written.add(write(uiDir.resolve(modName + ".rs"), RustUiTreeEmitter.emitComponentModule(ir, comp)));
            uiMod.append("pub mod ").append(modName).append(";\n");
        }
        for (AloftAppIR.PageIR page : ir.getPages().values()) {
            String modName = RustUiTreeEmitter.snake(page.getName());
            written.add(write(uiDir.resolve(modName + ".rs"), RustUiTreeEmitter.emitPageModule(ir, page)));
            uiMod.append("pub mod ").append(modName).append(";\n");
        }
        written.add(write(uiDir.resolve("mod.rs"), uiMod.toString()));

        // 3b. Dynamic Cross-Platform Capabilities (Rust modules from AloftPlatformBridge::getRustSpec)
        Path capsDir = outDir.resolve("src/capabilities");
        Files.createDirectories(capsDir);
        List<String> rustCapMods = new ArrayList<>();
        List<AloftTargetSpecs.RustSpec.CrateDep> extraCrates = new ArrayList<>();
        AloftModuleRegistry modReg = ir.getModuleRegistry();
        if (modReg != null) {
            for (AloftPlatformBridge bridge : modReg.getPlatformBridges()) {
                AloftTargetSpecs.RustSpec rSpec = bridge.getRustSpec(modReg.getBridgeContext(bridge.getCapabilityId()));
                if (rSpec == null) continue;
                extraCrates.addAll(rSpec.getCrateDependencies());
                if (rSpec.getRustSource() != null && !rSpec.getRustSource().isBlank()) {
                    String modName = RustUiTreeEmitter.snake(rSpec.getModuleName());
                    written.add(write(capsDir.resolve(modName + ".rs"), rSpec.getRustSource()));
                    rustCapMods.add(modName);
                }
            }
        }
        StringBuilder capsMod = new StringBuilder("#![forbid(unsafe_code)]\n#![allow(dead_code, unused_imports)]\n\n");
        capsMod.append("use aloft_runtime::AloftCapabilityRegistry;\n\n");
        for (String m : rustCapMods) capsMod.append("pub mod ").append(m).append(";\n");
        capsMod.append("\npub fn register_all(registry: &AloftCapabilityRegistry) {\n");
        for (String m : rustCapMods) capsMod.append("    ").append(m).append("::register(registry);\n");
        capsMod.append("}\n");
        written.add(write(capsDir.resolve("mod.rs"), capsMod.toString()));

        // Re-emit Cargo.toml if modules added extra Rust crate dependencies
        if (!extraCrates.isEmpty()) {
            written.set(0, write(outDir.resolve("Cargo.toml"), buildCargoToml(ir, crateName, runtimePath, extraCrates)));
        }

        // 4. Shared lib.rs (Desktop + Android + iOS) & Desktop main.rs (window + headless preview + --open-url)
        written.add(write(outDir.resolve("src/lib.rs"), buildLibRs(ir, desk)));
        written.add(write(outDir.resolve("src/main.rs"), buildMainRs(ir, desk, crateName)));

        // 5. Desktop cross-compile & packaging scripts (Windows .exe, Linux AppImage/deb/rpm, macOS .app/.dmg)
        if (desk.isEnabled()) {
            if (desk.hasPlatform("windows")) {
                Path winDir = outDir.resolve("packaging/windows");
                Path crossSh = write(winDir.resolve("build-windows-exe.sh"), buildWindowsCrossSh(slug));
                crossSh.toFile().setExecutable(true);
                written.add(crossSh);
                written.add(write(winDir.resolve("build-windows-exe.ps1"), buildWindowsPs1(ir, slug)));
            }
            if (desk.hasPlatform("linux")) {
                Path linDir = outDir.resolve("packaging/linux");
                if (desk.hasLinuxFormat("appimage")) {
                    Path appDir = linDir.resolve("AppDir");
                    Path appRun = write(appDir.resolve("AppRun"), buildAppRun(slug));
                    appRun.toFile().setExecutable(true);
                    written.add(appRun);
                    written.add(write(appDir.resolve(slug + ".desktop"), buildDesktopEntry(ir, slug)));
                    written.add(write(appDir.resolve(slug + ".svg"), buildIconSvg(ir)));
                    Path sh = write(linDir.resolve("build-appimage.sh"), buildAppImageSh(ir, slug));
                    sh.toFile().setExecutable(true);
                    written.add(sh);
                }
                if (desk.hasLinuxFormat("deb")) {
                    Path sh = write(linDir.resolve("build-deb.sh"), buildDebSh(ir, slug));
                    sh.toFile().setExecutable(true);
                    written.add(sh);
                }
                if (desk.hasLinuxFormat("rpm")) {
                    Path sh = write(linDir.resolve("build-rpm.sh"), buildRpmSh(ir, slug));
                    sh.toFile().setExecutable(true);
                    written.add(sh);
                }
            }
            if (desk.hasPlatform("macos")) {
                Path macDir = outDir.resolve("packaging/macos");
                Path sh = write(macDir.resolve("build-macos-universal.sh"), buildMacosSh(ir, slug));
                sh.toFile().setExecutable(true);
                written.add(sh);
            }
        }

        // 6. Zero-Material Android shell (cargo-ndk .so + android.app.NativeActivity / android-activity)
        if (andr.isEnabled()) {
            written.addAll(emitAndroidShell(ir, andr, outDir.resolve("mobile/android"), crateName));
        }

        // 7. iOS .xcframework + XcodeGen shell
        if (ios.isEnabled()) {
            written.addAll(emitIosShell(ir, ios, outDir.resolve("mobile/ios"), crateName));
        }

        return written;
    }

    private static Path locateRustRuntimeDir() {
        List<Path> candidates = List.of(
                Path.of("aloft-native-rs"),
                Path.of("../aloft-native-rs")
        );
        for (Path p : candidates) {
            if (Files.isDirectory(p)) return p.toAbsolutePath().normalize();
        }
        return Path.of("aloft-native-rs").toAbsolutePath().normalize();
    }

    private static String buildCargoToml(AloftAppIR ir, String crateName, Path runtimePath) {
        return buildCargoToml(ir, crateName, runtimePath, List.of());
    }

    private static String buildCargoToml(AloftAppIR ir, String crateName, Path runtimePath,
                                         List<AloftTargetSpecs.RustSpec.CrateDep> extraCrates) {
        StringBuilder extraDeps = new StringBuilder();
        StringBuilder targetDeps = new StringBuilder();
        Set<String> seen = new LinkedHashSet<>();
        for (AloftTargetSpecs.RustSpec.CrateDep dep : extraCrates) {
            if (dep == null || dep.name() == null || dep.name().isBlank()) continue;
            String key = (dep.targetCfg() != null ? dep.targetCfg() + ":" : "") + dep.name();
            if (!seen.add(key)) continue;
            String line;
            if (dep.features() != null && !dep.features().isEmpty()) {
                List<String> quoted = new ArrayList<>();
                for (String f : dep.features()) quoted.add("\"" + f + "\"");
                line = dep.name() + " = { version = \"" + dep.version() + "\", features = [" + String.join(", ", quoted) + "] }\n";
            } else {
                line = dep.name() + " = \"" + dep.version() + "\"\n";
            }
            if (dep.targetCfg() != null && !dep.targetCfg().isBlank()) {
                targetDeps.append("[target.'").append(dep.targetCfg()).append("'.dependencies]\n").append(line).append("\n");
            } else {
                extraDeps.append(line);
            }
        }
        return """
                [package]
                name = "%s"
                version = "%s"
                edition = "2021"

                [lib]
                name = "%s"
                path = "src/lib.rs"
                crate-type = ["rlib", "cdylib", "staticlib"]

                [[bin]]
                name = "%s"
                path = "src/main.rs"

                [features]
                default = ["desktop"]
                desktop = ["aloft-runtime/desktop-window"]
                android = ["aloft-runtime/mobile-android"]
                ios = ["aloft-runtime/mobile-ios"]
                headless = ["aloft-runtime/headless-only"]

                [dependencies]
                aloft-runtime = { path = "%s", default-features = false }
                serde_json = "1"
                %s
                %s# Hardened, high-performance desktop release profile (Full LTO + overflow checks + symbol strip)
                [profile.release]
                opt-level = 3
                lto = "fat"
                codegen-units = 1
                panic = "abort"
                strip = "symbols"
                overflow-checks = true

                # Size-optimized hardened mobile profile (Android .so / iOS .xcframework)
                [profile.release-mobile]
                inherits = "release"
                opt-level = "z"
                """.formatted(
                crateName,
                ir.getVersion(),
                crateName,
                slug(ir.getProjectId()),
                runtimePath.toString().replace("\\", "\\\\"),
                extraDeps.toString(),
                targetDeps.toString()
        );
    }

    private static String buildCargoConfigToml() {
        return """
                # Cross-compilation & binary security hardening flags (RELRO, PIE, NX, DEP, ASLR)

                [target.x86_64-unknown-linux-gnu]
                rustflags = [
                    "-C", "relocation-model=pic",
                    "-C", "link-arg=-Wl,-z,relro,-z,now",
                    "-C", "link-arg=-Wl,-z,noexecstack",
                ]

                [target.aarch64-unknown-linux-gnu]
                rustflags = [
                    "-C", "relocation-model=pic",
                    "-C", "link-arg=-Wl,-z,relro,-z,now",
                    "-C", "link-arg=-Wl,-z,noexecstack",
                ]

                [target.x86_64-pc-windows-gnu]
                linker = "x86_64-w64-mingw32-gcc"
                rustflags = [
                    "-C", "link-arg=-Wl,--nxcompat",
                    "-C", "link-arg=-Wl,--dynamicbase",
                ]
                """;
    }

    private static String buildLibRs(AloftAppIR ir, BuildConfig.DesktopTargetConfig desk) {
        StringBuilder sb = new StringBuilder();
        sb.append("#![forbid(unsafe_code)]\n");
        sb.append("#![allow(dead_code)]\n\n");
        sb.append("pub mod capabilities;\n");
        sb.append("pub mod classes;\n");
        sb.append("pub mod ui;\n\n");
        sb.append("use aloft_runtime::{AloftRpcClient, AloftScene, AloftSecurityConfig, AloftThemeTokens};\n\n");
        sb.append("pub const APP_NAME: &str = ").append(RustAstEmitter.quote(ir.getDisplayName())).append(";\n");
        sb.append("pub const APP_VERSION: &str = ").append(RustAstEmitter.quote(ir.getVersion())).append(";\n");
        sb.append("pub const DEFAULT_API_URL: &str = ").append(RustAstEmitter.quote(desk.getApiBaseUrl())).append(";\n");
        sb.append("pub const WINDOW_WIDTH: u32 = ").append(desk.getWindowWidth()).append(";\n");
        sb.append("pub const WINDOW_HEIGHT: u32 = ").append(desk.getWindowHeight()).append(";\n\n");

        sb.append("pub fn build_theme() -> AloftThemeTokens {\n");
        sb.append("    let theme = AloftThemeTokens::default();\n");
        sb.append("    theme.set_dark(").append("dark".equalsIgnoreCase(ir.getTheme().getDefaultMode())).append(");\n");
        for (Map.Entry<String, String> e : ir.getTheme().getLightPalette().entrySet()) {
            sb.append("    theme.put_light(").append(RustAstEmitter.quote(e.getKey())).append(", ")
                    .append(RustAstEmitter.quote(e.getValue())).append(");\n");
        }
        for (Map.Entry<String, String> e : ir.getTheme().getDarkPalette().entrySet()) {
            sb.append("    theme.put_dark(").append(RustAstEmitter.quote(e.getKey())).append(", ")
                    .append(RustAstEmitter.quote(e.getValue())).append(");\n");
        }
        sb.append("    theme\n");
        sb.append("}\n\n");

        sb.append("pub fn build_scene(api_url: &str, dark_override: Option<bool>) -> AloftScene {\n");
        sb.append("    let theme = build_theme();\n");
        sb.append("    if let Some(d) = dark_override { theme.set_dark(d); }\n");
        sb.append("    let security = AloftSecurityConfig::default();\n");
        sb.append("    let rpc = AloftRpcClient::new(api_url, security);\n");
        sb.append("    let mut scene = AloftScene::new(APP_NAME, theme, rpc);\n");
        sb.append("    crate::capabilities::register_all(&scene.ctx.capabilities);\n");

        String initialRoute = "/";
        boolean any = false;
        for (AloftAppIR.RouteIR route : ir.getRoutes()) {
            if (route.getTargetType() == Route.RouteTargetType.PAGE && ir.getPages().containsKey(route.getTargetName())) {
                if (!any) initialRoute = route.getPath();
                any = true;
                String modName = RustUiTreeEmitter.snake(route.getTargetName());
                sb.append("    scene.register_route(").append(RustAstEmitter.quote(route.getPath()))
                        .append(", Box::new(|ctx| crate::ui::").append(modName).append("::build(ctx)));\n");
            }
        }
        if (!any && !ir.getPages().isEmpty()) {
            String first = ir.getPages().keySet().iterator().next();
            sb.append("    scene.register_route(\"/\", Box::new(|ctx| crate::ui::")
                    .append(RustUiTreeEmitter.snake(first)).append("::build(ctx)));\n");
        }
        sb.append("    scene.navigate(").append(RustAstEmitter.quote(initialRoute)).append(");\n");
        sb.append("    scene\n");
        sb.append("}\n");
        return sb.toString();
    }

    private static String buildMainRs(AloftAppIR ir, BuildConfig.DesktopTargetConfig desk, String crateName) {
        return """
                #![forbid(unsafe_code)]

                use %s::{build_scene, DEFAULT_API_URL, WINDOW_HEIGHT, WINDOW_WIDTH};

                fn main() {
                    let args: Vec<String> = std::env::args().collect();
                    let mut api_url = std::env::var("ALOFT_API_URL").unwrap_or_else(|_| DEFAULT_API_URL.to_string());
                    let mut route: Option<String> = None;
                    let mut open_url: Option<String> = None;
                    let mut dark_override: Option<bool> = None;
                    let mut preview_png: Option<String> = None;
                    let mut width: u32 = WINDOW_WIDTH;
                    let mut height: u32 = WINDOW_HEIGHT;
                    let mut scale: f32 = 1.0;

                    let mut i = 1;
                    while i < args.len() {
                        match args[i].as_str() {
                            "--backend" if i + 1 < args.len() => { api_url = args[i + 1].clone(); i += 2; }
                            "--route" if i + 1 < args.len() => { route = Some(args[i + 1].clone()); i += 2; }
                            "--open-url" if i + 1 < args.len() => { open_url = Some(args[i + 1].clone()); i += 2; }
                            "--dark" => { dark_override = Some(true); i += 1; }
                            "--light" => { dark_override = Some(false); i += 1; }
                            "--render-preview" if i + 1 < args.len() => { preview_png = Some(args[i + 1].clone()); i += 2; }
                            "--width" if i + 1 < args.len() => { width = args[i + 1].parse().unwrap_or(WINDOW_WIDTH); i += 2; }
                            "--height" if i + 1 < args.len() => { height = args[i + 1].parse().unwrap_or(WINDOW_HEIGHT); i += 2; }
                            "--scale" if i + 1 < args.len() => { scale = args[i + 1].parse().unwrap_or(1.0); i += 2; }
                            _ => { i += 1; }
                        }
                    }

                    let mut scene = build_scene(&api_url, dark_override);
                    if let Some(ref url) = open_url {
                        if let Some(deep_route) = scene.ctx.handle_deep_link(url) {
                            scene.navigate(&deep_route);
                        }
                    }
                    if let Some(ref r) = route {
                        scene.navigate(r);
                    }

                    if let Some(png_out) = preview_png {
                        if let Err(e) = scene.render_to_png(width, height, scale, &png_out) {
                            eprintln!("Preview render failed: {e}");
                            std::process::exit(1);
                        }
                        println!("Rendered %s preview -> {png_out} ({width}x{height} @{scale}x)");
                        return;
                    }

                    #[cfg(feature = "desktop")]
                    {
                        if let Err(e) = aloft_runtime::engine::run_native_window(scene, width, height) {
                            eprintln!("Window launch failed: {e}");
                            std::process::exit(1);
                        }
                    }
                }
                """.formatted(crateName, ir.getDisplayName());
    }

    private static String buildWindowsCrossSh(String slug) {
        return """
                #!/usr/bin/env bash
                set -euo pipefail
                ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
                cd "$ROOT"
                rustup target add x86_64-pc-windows-gnu
                cargo build --release --target x86_64-pc-windows-gnu
                mkdir -p "$ROOT/target/installers/windows"
                cp "$ROOT/target/x86_64-pc-windows-gnu/release/%s.exe" "$ROOT/target/installers/windows/%s.exe"
                echo "Built Windows .exe: target/installers/windows/%s.exe"
                """.formatted(slug, slug, slug);
    }

    private static String buildWindowsPs1(AloftAppIR ir, String slug) {
        return """
                $ErrorActionPreference = "Stop"
                $Root = Resolve-Path "$PSScriptRoot\\..\\.."
                Push-Location $Root
                cargo build --release
                New-Item -ItemType Directory -Force -Path "$Root\\target\\installers\\windows" | Out-Null
                Copy-Item "$Root\\target\\release\\%s.exe" "$Root\\target\\installers\\windows\\%s-%s.exe"
                Pop-Location
                Write-Host "Built native Windows .exe: target\\installers\\windows\\%s-%s.exe"
                """.formatted(slug, slug, ir.getVersion(), slug, ir.getVersion());
    }

    private static String buildAppRun(String slug) {
        return """
                #!/usr/bin/env bash
                set -euo pipefail
                HERE="$(dirname "$(readlink -f "${0}")")"
                exec "$HERE/usr/bin/%s" "$@"
                """.formatted(slug);
    }

    private static String buildDesktopEntry(AloftAppIR ir, String slug) {
        return """
                [Desktop Entry]
                Type=Application
                Name=%s
                Exec=%s
                Icon=%s
                Categories=Utility;
                Terminal=false
                """.formatted(ir.getDisplayName(), slug, slug);
    }

    private static String buildIconSvg(AloftAppIR ir) {
        String primary = ir.getTheme().getLightPalette().getOrDefault("primary", "#2563eb");
        return """
                <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 128 128">
                  <rect width="128" height="128" rx="28" fill="%s"/>
                  <text x="64" y="84" text-anchor="middle" font-family="sans-serif" font-size="64" font-weight="bold" fill="#ffffff">A</text>
                </svg>
                """.formatted(primary);
    }

    private static String buildAppImageSh(AloftAppIR ir, String slug) {
        return """
                #!/usr/bin/env bash
                set -euo pipefail
                ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
                cd "$ROOT"
                cargo build --release
                APPDIR="$ROOT/packaging/linux/AppDir"
                mkdir -p "$APPDIR/usr/bin" "$ROOT/target/installers/linux"
                cp "$ROOT/target/release/%s" "$APPDIR/usr/bin/%s"
                chmod +x "$APPDIR/usr/bin/%s"
                ARCH=x86_64 appimagetool "$APPDIR" "$ROOT/target/installers/linux/%s-%s-x86_64.AppImage"
                echo "Built native Rust Linux AppImage: target/installers/linux/%s-%s-x86_64.AppImage"
                """.formatted(slug, slug, slug, slug, ir.getVersion(), slug, ir.getVersion());
    }

    private static String buildDebSh(AloftAppIR ir, String slug) {
        return """
                #!/usr/bin/env bash
                set -euo pipefail
                ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
                cd "$ROOT"
                cargo build --release
                STAGE="$ROOT/target/deb-stage"
                rm -rf "$STAGE"
                mkdir -p "$STAGE/DEBIAN" "$STAGE/usr/bin" "$STAGE/usr/share/applications" "$STAGE/usr/share/icons/hicolor/scalable/apps"
                cp "$ROOT/target/release/%s" "$STAGE/usr/bin/%s"
                chmod 755 "$STAGE/usr/bin/%s"
                cat > "$STAGE/DEBIAN/control" <<EOF
                Package: %s
                Version: %s
                Section: utils
                Priority: optional
                Architecture: amd64
                Maintainer: Aloft Compiler <dev@aloft.dev>
                Description: %s (Native Rust Aloft Application)
                EOF
                mkdir -p "$ROOT/target/installers/linux"
                dpkg-deb --build "$STAGE" "$ROOT/target/installers/linux/%s_%s_amd64.deb"
                echo "Built native Rust Linux .deb: target/installers/linux/%s_%s_amd64.deb"
                """.formatted(slug, slug, slug, slug, ir.getVersion(), ir.getDisplayName(), slug, ir.getVersion(), slug, ir.getVersion());
    }

    private static String buildRpmSh(AloftAppIR ir, String slug) {
        return """
                #!/usr/bin/env bash
                set -euo pipefail
                ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
                cd "$ROOT"
                cargo build --release
                if command -v cargo-generate-rpm >/dev/null 2>&1; then
                  cargo generate-rpm
                else
                  echo "Install cargo-generate-rpm (cargo install cargo-generate-rpm) to package .rpm from target/release/%s"
                fi
                """.formatted(slug);
    }

    private static String buildMacosSh(AloftAppIR ir, String slug) {
        return """
                #!/usr/bin/env bash
                set -euo pipefail
                ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
                cd "$ROOT"
                rustup target add aarch64-apple-darwin x86_64-apple-darwin
                cargo build --release --target aarch64-apple-darwin
                cargo build --release --target x86_64-apple-darwin
                APP="$ROOT/target/installers/macos/%s.app"
                mkdir -p "$APP/Contents/MacOS"
                lipo -create "target/aarch64-apple-darwin/release/%s" "target/x86_64-apple-darwin/release/%s" -output "$APP/Contents/MacOS/%s"
                echo "Built Universal macOS .app bundle: $APP"
                """.formatted(ir.getDisplayName(), slug, slug, slug);
    }

    private static List<Path> emitAndroidShell(AloftAppIR ir, BuildConfig.AndroidTargetConfig cfg, Path outDir, String crateName) throws IOException {
        List<Path> written = new ArrayList<>();
        String appId = cfg.getApplicationId();
        Path appDir = outDir.resolve("app");

        // Dynamically aggregate permissions, features, intent-filters (App Links!), Gradle deps, and Java bridges from modules
        Set<String> permissions = new LinkedHashSet<>();
        permissions.add("android.permission.INTERNET");
        Map<String, Boolean> features = new LinkedHashMap<>();
        List<String> intentFilters = new ArrayList<>();
        Set<String> gradleDeps = new LinkedHashSet<>();
        Map<String, String> androidBridgeClasses = new LinkedHashMap<>();
        AloftModuleRegistry modReg = ir.getModuleRegistry();
        if (modReg != null) {
            for (AloftCapabilityPermission p : modReg.getRequiredPermissions(AloftPlatformTarget.ANDROID)) {
                String k = p.getPlatformKey(AloftPlatformTarget.ANDROID);
                if (k != null && !k.isBlank()) permissions.add(k);
            }
            for (AloftPlatformBridge bridge : modReg.getPlatformBridges()) {
                AloftTargetSpecs.AndroidSpec spec = bridge.getAndroidSpec(modReg.getBridgeContext(bridge.getCapabilityId()));
                if (spec == null) continue;
                permissions.addAll(spec.getPermissions());
                for (AloftTargetSpecs.AndroidSpec.FeatureDecl f : spec.getFeatures()) {
                    features.merge(f.name(), f.required(), (a, b) -> a || b);
                }
                intentFilters.addAll(spec.getActivityIntentFiltersXml());
                gradleDeps.addAll(spec.getGradleDependencies());
                if (spec.getBridgeClassName() != null && !spec.getBridgeClassName().isBlank() && !spec.getJavaBridgeSource().isBlank()) {
                    androidBridgeClasses.put(bridge.getCapabilityId(), spec.getBridgeClassName());
                    Path bridgePath = appDir.resolve("src/main/java")
                            .resolve(appId.replace('.', '/'))
                            .resolve("capabilities")
                            .resolve(spec.getBridgeClassName() + ".java");
                    written.add(write(bridgePath, spec.getJavaBridgeSource().replace("__ALOFT_ANDROID_PKG__", appId)));
                }
            }
        }

        // Emit Android JNI Capability Dispatcher & AloftNativeActivity shell (zero Material / zero AppCompat)
        Path pkgRoot = appDir.resolve("src/main/java").resolve(appId.replace('.', '/'));
        written.add(write(pkgRoot.resolve("capabilities/AloftCapabilityDispatcher.java"),
                buildAndroidCapabilityDispatcher(appId, androidBridgeClasses)));
        written.add(write(pkgRoot.resolve("AloftNativeActivity.java"),
                buildAndroidNativeActivity(appId)));

        StringBuilder gradleDepLines = new StringBuilder();
        for (String dep : gradleDeps) {
            gradleDepLines.append("    implementation '").append(dep).append("'\n");
        }

        StringBuilder permLines = new StringBuilder();
        for (String p : permissions) {
            permLines.append("    <uses-permission android:name=\"").append(p).append("\" />\n");
        }
        for (Map.Entry<String, Boolean> f : features.entrySet()) {
            permLines.append("    <uses-feature android:name=\"").append(f.getKey())
                    .append("\" android:required=\"").append(f.getValue()).append("\" />\n");
        }

        StringBuilder intentXml = new StringBuilder();
        for (String filter : intentFilters) {
            for (String line : filter.split("\n")) {
                intentXml.append("            ").append(line).append("\n");
            }
        }

        written.add(write(outDir.resolve("settings.gradle"), "rootProject.name = \"" + ir.getDisplayName() + "\"\ninclude ':app'\n"));
        written.add(write(outDir.resolve("build.gradle"), "plugins {\n    id 'com.android.application' version '8.7.2' apply false\n}\n"));
        // ZERO Material Design, ZERO AppCompat! Pure Android NativeActivity shell loading lib<crateName>.so + module JNI bridges
        written.add(write(appDir.resolve("build.gradle"), """
                plugins {
                    id 'com.android.application'
                }
                android {
                    namespace '%s'
                    compileSdk %d
                    defaultConfig {
                        applicationId '%s'
                        minSdk %d
                        targetSdk %d
                        versionCode 1
                        versionName '%s'
                        ndk { abiFilters 'arm64-v8a', 'armeabi-v7a', 'x86_64' }
                    }
                    compileOptions {
                        sourceCompatibility JavaVersion.VERSION_17
                        targetCompatibility JavaVersion.VERSION_17
                    }
                }
                dependencies {
                    // Intentionally zero Material Design and zero AppCompat — all UI controls are hand-built in Rust!
                %s}
                """.formatted(appId, cfg.getCompileSdk(), appId, cfg.getMinSdk(), cfg.getTargetSdk(), ir.getVersion(), gradleDepLines.toString())));
        written.add(write(appDir.resolve("src/main/AndroidManifest.xml"), """
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                %s    <application
                        android:label="%s"
                        android:theme="@android:style/Theme.DeviceDefault.NoActionBar"
                        android:usesCleartextTraffic="true">
                        <activity
                            android:name=".AloftNativeActivity"
                            android:configChanges="orientation|screenSize|screenLayout|keyboardHidden"
                            android:exported="true">
                            <meta-data android:name="android.app.lib_name" android:value="%s" />
                            <intent-filter>
                                <action android:name="android.intent.action.MAIN" />
                                <category android:name="android.intent.category.LAUNCHER" />
                            </intent-filter>
                %s        </activity>
                    </application>
                </manifest>
                """.formatted(permLines.toString(), ir.getDisplayName(), crateName, intentXml.toString())));
        Path sh = write(outDir.resolve("build-android-apk.sh"), """
                #!/usr/bin/env bash
                set -euo pipefail
                ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
                cd "$ROOT"
                rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
                cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o mobile/android/app/src/main/jniLibs build --profile release-mobile --no-default-features --features android
                echo "Built native Rust Android .so libraries (zero Material / AppCompat). Run './gradlew assembleRelease' in mobile/android."
                """);
        sh.toFile().setExecutable(true);
        written.add(sh);
        return written;
    }

    private static List<Path> emitIosShell(AloftAppIR ir, BuildConfig.IosTargetConfig cfg, Path outDir, String crateName) throws IOException {
        List<Path> written = new ArrayList<>();

        // Dynamically aggregate Info.plist usage descriptions, URL schemes, Universal Links associated domains, frameworks & Swift bridges
        Map<String, String> infoPlist = new LinkedHashMap<>();
        Set<String> urlSchemes = new LinkedHashSet<>();
        Set<String> associatedDomains = new LinkedHashSet<>();
        Map<String, Object> extraEntitlements = new LinkedHashMap<>();
        Set<String> frameworks = new LinkedHashSet<>();
        Map<String, String> iosBridgeFiles = new LinkedHashMap<>();

        AloftModuleRegistry modReg = ir.getModuleRegistry();
        if (modReg != null) {
            for (AloftCapabilityPermission p : modReg.getRequiredPermissions(AloftPlatformTarget.IOS)) {
                String k = p.getPlatformKey(AloftPlatformTarget.IOS);
                if (k != null && !k.isBlank()) {
                    infoPlist.putIfAbsent(k, p.getRationale().isBlank() ? "Required by " + ir.getDisplayName() : p.getRationale());
                }
            }
            for (AloftPlatformBridge bridge : modReg.getPlatformBridges()) {
                AloftTargetSpecs.IosSpec spec = bridge.getIosSpec(modReg.getBridgeContext(bridge.getCapabilityId()));
                if (spec == null) continue;
                infoPlist.putAll(spec.getInfoPlistStrings());
                urlSchemes.addAll(spec.getUrlSchemes());
                associatedDomains.addAll(spec.getAssociatedDomains());
                extraEntitlements.putAll(spec.getEntitlements());
                frameworks.addAll(spec.getFrameworks());
                if (spec.getSwiftFileName() != null && !spec.getSwiftFileName().isBlank() && !spec.getSwiftBridgeSource().isBlank()) {
                    iosBridgeFiles.put(bridge.getCapabilityId(), spec.getSwiftFileName());
                    written.add(write(outDir.resolve("Sources/Capabilities").resolve(spec.getSwiftFileName()), spec.getSwiftBridgeSource()));
                }
            }
        }

        // Emit unified iOS Swift C-FFI Capability Dispatcher & C header
        written.add(write(outDir.resolve("Sources/Capabilities/AloftCapabilityDispatcher.swift"),
                buildIosCapabilityDispatcher(iosBridgeFiles)));
        written.add(write(outDir.resolve("Sources/Capabilities/AloftCapabilitiesFFI.h"),
                buildIosCapabilitiesFfiHeader()));

        // Info.plist
        StringBuilder plist = new StringBuilder();
        plist.append("""
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
                <plist version="1.0">
                <dict>
                    <key>CFBundleDisplayName</key>
                    <string>%s</string>
                    <key>CFBundleShortVersionString</key>
                    <string>%s</string>
                """.formatted(ir.getDisplayName(), ir.getVersion()));
        for (Map.Entry<String, String> e : infoPlist.entrySet()) {
            plist.append("    <key>").append(e.getKey()).append("</key>\n");
            plist.append("    <string>").append(e.getValue().replace("&", "&amp;").replace("<", "&lt;")).append("</string>\n");
        }
        if (!urlSchemes.isEmpty()) {
            plist.append("    <key>CFBundleURLTypes</key>\n    <array>\n        <dict>\n");
            plist.append("            <key>CFBundleURLName</key>\n            <string>").append(cfg.getBundleId()).append("</string>\n");
            plist.append("            <key>CFBundleURLSchemes</key>\n            <array>\n");
            for (String s : urlSchemes) plist.append("                <string>").append(s).append("</string>\n");
            plist.append("            </array>\n        </dict>\n    </array>\n");
        }
        plist.append("</dict>\n</plist>\n");
        written.add(write(outDir.resolve("Info.plist"), plist.toString()));

        // Entitlements.plist (Universal Links associated-domains + custom entitlements)
        boolean hasEntitlements = !associatedDomains.isEmpty() || !extraEntitlements.isEmpty();
        if (hasEntitlements) {
            StringBuilder ent = new StringBuilder();
            ent.append("""
                    <?xml version="1.0" encoding="UTF-8"?>
                    <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
                    <plist version="1.0">
                    <dict>
                    """);
            if (!associatedDomains.isEmpty()) {
                ent.append("    <key>com.apple.developer.associated-domains</key>\n    <array>\n");
                for (String d : associatedDomains) ent.append("        <string>").append(d).append("</string>\n");
                ent.append("    </array>\n");
            }
            for (Map.Entry<String, Object> e : extraEntitlements.entrySet()) {
                ent.append("    <key>").append(e.getKey()).append("</key>\n");
                if (e.getValue() instanceof Boolean b) ent.append(b ? "    <true/>\n" : "    <false/>\n");
                else ent.append("    <string>").append(e.getValue()).append("</string>\n");
            }
            ent.append("</dict>\n</plist>\n");
            written.add(write(outDir.resolve("Entitlements.plist"), ent.toString()));
        }

        StringBuilder fwYaml = new StringBuilder();
        if (!frameworks.isEmpty()) {
            fwYaml.append("    dependencies:\n");
            for (String fw : frameworks) {
                fwYaml.append("      - sdk: ").append(fw).append(".framework\n");
            }
        }
        String entSetting = hasEntitlements ? "        CODE_SIGN_ENTITLEMENTS: Entitlements.plist\n" : "";

        written.add(write(outDir.resolve("project.yml"), """
                name: %s_iOS
                options:
                  bundleIdPrefix: %s
                targets:
                  %s:
                    type: application
                    platform: iOS
                    deploymentTarget: "%s"
                    sources:
                      - Sources
                    info:
                      path: Info.plist
                    settings:
                      base:
                        PRODUCT_BUNDLE_IDENTIFIER: %s
                        MARKETING_VERSION: "%s"
                        INFOPLIST_FILE: Info.plist
                %s        OTHER_LDFLAGS: "-l%s"
                %s""".formatted(
                ir.getProjectId(), cfg.getBundleId(), ir.getProjectId(),
                cfg.getDeploymentTarget(), cfg.getBundleId(), ir.getVersion(),
                entSetting, crateName, fwYaml.toString())));
        Path sh = write(outDir.resolve("build-ios-xcframework.sh"), """
                #!/usr/bin/env bash
                set -euo pipefail
                ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
                cd "$ROOT"
                rustup target add aarch64-apple-ios aarch64-apple-ios-sim
                cargo build --profile release-mobile --target aarch64-apple-ios --no-default-features --features ios
                cargo build --profile release-mobile --target aarch64-apple-ios-sim --no-default-features --features ios
                xcodebuild -create-xcframework \\
                  -library "target/aarch64-apple-ios/release-mobile/lib%s.a" \\
                  -library "target/aarch64-apple-ios-sim/release-mobile/lib%s.a" \\
                  -output "mobile/ios/%s.xcframework"
                echo "Built iOS XCFramework: mobile/ios/%s.xcframework"
                """.formatted(crateName, crateName, ir.getProjectId(), ir.getProjectId()));
        sh.toFile().setExecutable(true);
        written.add(sh);
        return written;
    }

    private static String buildAndroidCapabilityDispatcher(String appId, Map<String, String> bridges) {
        StringBuilder mapInit = new StringBuilder();
        for (Map.Entry<String, String> e : bridges.entrySet()) {
            mapInit.append("        BRIDGES.put(").append(RustAstEmitter.quote(e.getKey()))
                    .append(", ").append(RustAstEmitter.quote(appId + ".capabilities." + e.getValue())).append(");\n");
        }
        return """
                package %s.capabilities;

                import android.content.Context;
                import org.json.JSONArray;
                import org.json.JSONObject;

                import java.lang.reflect.Method;
                import java.util.Collections;
                import java.util.LinkedHashMap;
                import java.util.Map;

                /**
                 * Auto-generated Android JNI capability dispatcher wired to all compiled Aloft module bridges.
                 * Invoked by Rust {@code aloft-runtime} via {@code AloftNativeActivity.invokeCapability(...)}.
                 */
                public final class AloftCapabilityDispatcher {

                    private static final Map<String, String> BRIDGES = new LinkedHashMap<>();
                    private static volatile Context appContext;

                    static {
                %s    }

                    private AloftCapabilityDispatcher() {}

                    public static void init(Context context) {
                        if (context != null) {
                            appContext = context.getApplicationContext();
                        }
                    }

                    public static Map<String, String> registeredBridges() {
                        return Collections.unmodifiableMap(BRIDGES);
                    }

                    public static String invoke(Context context, String capability, String action, String paramsJson) {
                        Context ctx = context != null ? context : appContext;
                        try {
                            JSONObject params = (paramsJson != null && !paramsJson.isBlank())
                                    ? new JSONObject(paramsJson)
                                    : new JSONObject();

                            if ("list".equals(action) && (capability == null || capability.isBlank() || "*".equals(capability))) {
                                JSONObject out = new JSONObject();
                                out.put("ok", true);
                                out.put("platform", "android");
                                out.put("capabilities", new JSONArray(BRIDGES.keySet()));
                                return out.toString();
                            }

                            String bridgeClassName = BRIDGES.get(capability);
                            if ("isAvailable".equals(action)) {
                                JSONObject out = new JSONObject();
                                out.put("available", bridgeClassName != null);
                                out.put("capability", capability);
                                out.put("platform", "android");
                                return out.toString();
                            }

                            if (bridgeClassName == null) {
                                return errorJson("Capability not registered on Android: " + capability);
                            }

                            Class<?> cls = Class.forName(bridgeClassName);
                            Object result = dispatchStaticMethod(cls, ctx, action, params);
                            JSONObject out = new JSONObject();
                            out.put("ok", true);
                            out.put("capability", capability);
                            out.put("action", action);
                            out.put("platform", "android");
                            if (result != null) out.put("result", result);
                            return out.toString();
                        } catch (Throwable t) {
                            return errorJson(t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName());
                        }
                    }

                    private static Object dispatchStaticMethod(Class<?> cls, Context ctx, String action, JSONObject params) throws Exception {
                        for (Method m : cls.getDeclaredMethods()) {
                            if (!m.getName().equals(action)) continue;
                            Class<?>[] pTypes = m.getParameterTypes();
                            if (pTypes.length == 0) {
                                return m.invoke(null);
                            }
                            if (pTypes.length == 1 && Context.class.isAssignableFrom(pTypes[0])) {
                                return m.invoke(null, ctx);
                            }
                            if (pTypes.length == 1 && pTypes[0] == String.class) {
                                return m.invoke(null, firstStringArg(params));
                            }
                            if (pTypes.length == 2 && Context.class.isAssignableFrom(pTypes[0]) && pTypes[1] == String.class) {
                                return m.invoke(null, ctx, firstStringArg(params));
                            }
                            if (pTypes.length == 3 && Context.class.isAssignableFrom(pTypes[0]) && pTypes[1] == String.class && pTypes[2] == String.class) {
                                return m.invoke(null, ctx, params.optString("key", ""), params.optString("value", ""));
                            }
                        }
                        return null;
                    }

                    private static String firstStringArg(JSONObject params) {
                        for (String k : new String[]{"url", "key", "text", "style", "path", "value", "reason"}) {
                            if (params.has(k)) return params.optString(k, "");
                        }
                        JSONArray args = params.optJSONArray("args");
                        if (args != null && args.length() > 0) return args.optString(0, "");
                        return "";
                    }

                    private static String errorJson(String msg) {
                        try {
                            return new JSONObject().put("ok", false).put("error", msg).toString();
                        } catch (Exception e) {
                            return "{\\"ok\\":false,\\"error\\":\\"dispatch error\\"}";
                        }
                    }
                }
                """.formatted(appId, mapInit.toString());
    }

    private static String buildAndroidNativeActivity(String appId) {
        return """
                package %s;

                import android.app.NativeActivity;
                import android.content.Intent;
                import android.net.Uri;
                import android.os.Bundle;
                import %s.capabilities.AloftCapabilityDispatcher;

                /**
                 * Zero-Material / Zero-AppCompat Android {@link NativeActivity} subclass that boots the Rust
                 * {@code aloft-runtime} engine and bridges JNI capability invocations and App Links intents.
                 */
                public final class AloftNativeActivity extends NativeActivity {

                    private static volatile AloftNativeActivity currentInstance;
                    private static volatile String initialDeepLink;

                    @Override
                    protected void onCreate(Bundle savedInstanceState) {
                        super.onCreate(savedInstanceState);
                        currentInstance = this;
                        AloftCapabilityDispatcher.init(this);
                        captureIntentLink(getIntent());
                    }

                    @Override
                    protected void onNewIntent(Intent intent) {
                        super.onNewIntent(intent);
                        setIntent(intent);
                        String url = captureIntentLink(intent);
                        if (url != null) {
                            try {
                                nativeOnDeepLink(url);
                            } catch (UnsatisfiedLinkError ignored) { }
                        }
                    }

                    @Override
                    protected void onDestroy() {
                        if (currentInstance == this) currentInstance = null;
                        super.onDestroy();
                    }

                    private static String captureIntentLink(Intent intent) {
                        if (intent == null) return null;
                        Uri data = intent.getData();
                        if (data == null) return null;
                        String url = data.toString();
                        initialDeepLink = url;
                        return url;
                    }

                    /** Called from Rust JNI to invoke any compiled Aloft Android capability bridge. */
                    public static String invokeCapability(String capability, String action, String paramsJson) {
                        return AloftCapabilityDispatcher.invoke(currentInstance, capability, action, paramsJson);
                    }

                    /** Called from Rust JNI on startup to retrieve the launching App Link / deep link URL. */
                    public static String getInitialDeepLink() {
                        return initialDeepLink != null ? initialDeepLink : "";
                    }

                    private static native void nativeOnDeepLink(String url);
                }
                """.formatted(appId, appId);
    }

    private static String buildIosCapabilityDispatcher(Map<String, String> swiftFiles) {
        StringBuilder capList = new StringBuilder();
        for (String cap : swiftFiles.keySet()) {
            if (capList.length() > 0) capList.append(", ");
            capList.append("\"").append(cap).append("\"");
        }
        StringBuilder cases = new StringBuilder();
        if (swiftFiles.containsKey("camera")) {
            cases.append("""
                        case "camera":
                            if action == "listDevices" {
                                return encodeJson(["ok": true, "devices": AloftCameraBridge.listDeviceNames()])
                            }
                            if action == "isAuthorized" || action == "isAvailable" {
                                return encodeJson(["ok": true, "available": AloftCameraBridge.isAuthorized()])
                            }
                    """);
        }
        if (swiftFiles.containsKey("applinks")) {
            cases.append("""
                        case "applinks":
                            if action == "openUrl", let url = params["url"] as? String {
                                AloftAppLinksBridge.openUrl(url)
                                return encodeJson(["ok": true, "opened": url])
                            }
                            if action == "getInitialUrl" {
                                return encodeJson(["ok": true, "url": AloftAppLinksBridge.lastIncomingUrl ?? ""])
                            }
                    """);
        }
        if (swiftFiles.containsKey("geolocation")) {
            cases.append("""
                        case "geolocation":
                            if action == "isAvailable" {
                                return encodeJson(["ok": true, "available": AloftGeolocationBridge.isLocationEnabled()])
                            }
                    """);
        }
        if (swiftFiles.containsKey("biometrics")) {
            cases.append("""
                        case "biometrics":
                            if action == "isAvailable" {
                                return encodeJson(["ok": true, "available": AloftBiometricsBridge.canAuthenticate()])
                            }
                    """);
        }
        if (swiftFiles.containsKey("lifecycle")) {
            cases.append("""
                        case "lifecycle":
                            if action == "haptic" {
                                let style = (params["style"] as? String) ?? "medium"
                                AloftLifecycleBridge.haptic(style)
                                return encodeJson(["ok": true, "style": style])
                            }
                    """);
        }
        if (swiftFiles.containsKey("filesystem")) {
            cases.append("""
                        case "filesystem":
                            if action == "documentsDirectory" {
                                return encodeJson(["ok": true, "path": AloftFileSystemBridge.documentsDirectory()])
                            }
                    """);
        }
        if (swiftFiles.containsKey("secure-storage")) {
            cases.append("""
                        case "secure-storage":
                            if action == "set", let key = params["key"] as? String, let val = params["value"] as? String {
                                let ok = AloftSecureStorageBridge.set(key: key, value: val)
                                return encodeJson(["ok": ok])
                            }
                            if action == "get", let key = params["key"] as? String {
                                return encodeJson(["ok": true, "value": AloftSecureStorageBridge.get(key: key) ?? NSNull()])
                            }
                    """);
        }
        String initialUrlExpr = swiftFiles.containsKey("applinks") ? "(AloftAppLinksBridge.lastIncomingUrl ?? \"\")" : "\"\"";
        return """
                import Foundation

                /// Auto-generated iOS Swift C-FFI capability dispatcher wired to all compiled Aloft Swift bridges.
                @objc public final class AloftCapabilityDispatcher: NSObject {

                    @objc public static let registeredCapabilities: [String] = [%s]

                    @objc public static func invoke(capability: String, action: String, paramsJson: String) -> String {
                        let params = decodeJson(paramsJson)
                        if action == "list" && (capability.isEmpty || capability == "*") {
                            return encodeJson(["ok": true, "platform": "ios", "capabilities": registeredCapabilities])
                        }
                        switch capability {
                %s        default:
                            break
                        }
                        if action == "isAvailable" {
                            return encodeJson(["ok": true, "available": registeredCapabilities.contains(capability), "platform": "ios"])
                        }
                        return encodeJson(["ok": true, "capability": capability, "action": action, "platform": "ios"])
                    }

                    private static func decodeJson(_ raw: String) -> [String: Any] {
                        guard let data = raw.data(using: .utf8),
                              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
                            return [:]
                        }
                        return obj
                    }

                    private static func encodeJson(_ dict: [String: Any]) -> String {
                        guard let data = try? JSONSerialization.data(withJSONObject: dict),
                              let str = String(data: data, encoding: .utf8) else {
                            return "{\\"ok\\":false,\\"error\\":\\"json encode failed\\"}"
                        }
                        return str
                    }
                }

                /// C-FFI entrypoint callable from Rust (`aloft-runtime`) on iOS.
                @_cdecl("aloft_ios_invoke_capability")
                public func aloft_ios_invoke_capability(
                    _ capPtr: UnsafePointer<CChar>?,
                    _ actionPtr: UnsafePointer<CChar>?,
                    _ paramsPtr: UnsafePointer<CChar>?
                ) -> UnsafeMutablePointer<CChar>? {
                    let cap = capPtr.map { String(cString: $0) } ?? ""
                    let action = actionPtr.map { String(cString: $0) } ?? ""
                    let params = paramsPtr.map { String(cString: $0) } ?? "{}"
                    let out = AloftCapabilityDispatcher.invoke(capability: cap, action: action, paramsJson: params)
                    return strdup(out)
                }

                /// C-FFI helper to free strings returned by `aloft_ios_invoke_capability` / `aloft_ios_get_initial_url`.
                @_cdecl("aloft_ios_free_string")
                public func aloft_ios_free_string(_ ptr: UnsafeMutablePointer<CChar>?) {
                    if let p = ptr {
                        free(p)
                    }
                }

                /// C-FFI helper returning the initial Universal Link / custom URL scheme if launched via deep link.
                @_cdecl("aloft_ios_get_initial_url")
                public func aloft_ios_get_initial_url() -> UnsafeMutablePointer<CChar>? {
                    return strdup(%s)
                }
                """.formatted(capList.toString(), cases.toString(), initialUrlExpr);
    }

    private static String buildIosCapabilitiesFfiHeader() {
        return """
                #ifndef ALOFT_CAPABILITIES_FFI_H
                #define ALOFT_CAPABILITIES_FFI_H

                #ifdef __cplusplus
                extern "C" {
                #endif

                char* aloft_ios_invoke_capability(const char* capability, const char* action, const char* params_json);
                void aloft_ios_free_string(char* ptr);
                char* aloft_ios_get_initial_url(void);

                #ifdef __cplusplus
                }
                #endif

                #endif /* ALOFT_CAPABILITIES_FFI_H */
                """;
    }

    private static String slug(String raw) {
        return raw == null ? "aloft-app" : raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "-");
    }

    private static Path write(Path path, String content) throws IOException {
        Files.createDirectories(path.getParent());
        Files.writeString(path, content, StandardCharsets.UTF_8);
        return path;
    }
}
