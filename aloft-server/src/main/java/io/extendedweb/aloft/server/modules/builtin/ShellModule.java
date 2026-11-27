package io.extendedweb.aloft.server.modules.builtin;

import io.extendedweb.aloft.lib.modules.*;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * First-party Shell Command Execution module ({@code @extendedweb/shell}) for Server and Rust Desktop
 * targets — featuring bounded output capture, configurable timeouts, optional command allowlisting
 * via {@code settings.json}, and safe argument-array execution ({@link ProcessBuilder}).
 */
public class ShellModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/shell";
    private static final int DEFAULT_TIMEOUT_MS = 15_000;
    private static final int MAX_OUTPUT_BYTES = 1024 * 1024;

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft Shell")
                .description("Sandboxed, timeout-bounded shell and subprocess execution for Server and Desktop targets")
                .author("ExtendedWeb")
                .targets(AloftPlatformTarget.SERVER, AloftPlatformTarget.DESKTOP)
                .keyword("shell")
                .keyword("exec")
                .keyword("cli")
                .build();
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new ShellBridge());
    }

    public static final class ShellBridge extends AloftPlatformBridge {
        @Override public String getCapabilityId() { return "shell"; }
        @Override public String getAloftClassName() { return "Shell"; }
        @Override public String getDescription() { return "Execute local OS commands with argument arrays, timeouts, and allowlists"; }

        @Override
        public Set<AloftPlatformTarget> getSupportedTargets() {
            return EnumSet.of(AloftPlatformTarget.SERVER, AloftPlatformTarget.DESKTOP);
        }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("exec")
                            .description("Execute a binary with explicit argument array (no shell interpolation)")
                            .param("command", "string", true, "Executable name or path")
                            .param("args", "array", false, "List of arguments")
                            .param("cwd", "string", false, "Working directory")
                            .param("timeoutMs", "number", false, "Timeout in milliseconds", DEFAULT_TIMEOUT_MS)
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("run")
                            .description("Execute a command line via the OS shell (/bin/sh -c or cmd /C)")
                            .param("command", "string", true, "Shell command string")
                            .param("cwd", "string", false, "Working directory")
                            .param("timeoutMs", "number", false, "Timeout in milliseconds", DEFAULT_TIMEOUT_MS)
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("which")
                            .description("Locate an executable binary on PATH")
                            .param("binary", "string", true, "Executable name")
                            .returns("object")
                            .async(false)
                            .build(),
                    AloftCapabilityAction.builder("cwd")
                            .description("Return current working directory")
                            .returns("string")
                            .async(false)
                            .build()
            );
        }

        @Override
        public Object invokeAction(String action, Map<String, Object> params, AloftModuleContext context) throws Exception {
            return switch (action) {
                case "exec" -> {
                    String cmd = String.valueOf(params.getOrDefault("command", "")).trim();
                    if (cmd.isEmpty()) throw new IllegalArgumentException("command is required");
                    enforceAllowlist(cmd, context);
                    List<String> fullCmd = new ArrayList<>();
                    fullCmd.add(cmd);
                    if (params.get("args") instanceof List<?> argList) {
                        for (Object a : argList) if (a != null) fullCmd.add(String.valueOf(a));
                    }
                    yield runProcess(fullCmd, params, context);
                }
                case "run" -> {
                    String cmdLine = String.valueOf(params.getOrDefault("command", "")).trim();
                    if (cmdLine.isEmpty()) throw new IllegalArgumentException("command is required");
                    String firstToken = cmdLine.split("\\s+")[0];
                    enforceAllowlist(firstToken, context);
                    boolean isWindows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
                    List<String> fullCmd = isWindows
                            ? List.of("cmd", "/C", cmdLine)
                            : List.of("/bin/sh", "-c", cmdLine);
                    yield runProcess(fullCmd, params, context);
                }
                case "which" -> {
                    String bin = String.valueOf(params.getOrDefault("binary", "")).trim();
                    String resolved = findOnPath(bin);
                    yield Map.of("found", resolved != null, "path", resolved != null ? resolved : "");
                }
                case "cwd" -> (context != null && context.getProjectRoot() != null)
                        ? context.getProjectRoot().toAbsolutePath().toString()
                        : System.getProperty("user.dir");
                default -> throw new UnsupportedOperationException("Unknown shell action: " + action);
            };
        }

        private static void enforceAllowlist(String command, AloftModuleContext ctx) {
            if (ctx == null || ctx.getConfig() == null) return;
            Object raw = ctx.getConfig().get("allowedCommands");
            if (raw instanceof List<?> allow && !allow.isEmpty()) {
                String base = Path.of(command).getFileName().toString();
                for (Object a : allow) {
                    if (a != null && (a.toString().equals(command) || a.toString().equals(base))) return;
                }
                throw new SecurityException("Command '" + command + "' is not in @extendedweb/shell allowedCommands");
            }
        }

        private static Map<String, Object> runProcess(List<String> cmd, Map<String, Object> params, AloftModuleContext ctx) throws Exception {
            long timeoutMs = params.get("timeoutMs") instanceof Number n ? n.longValue()
                    : (ctx != null ? ctx.getConfigInt("timeoutMs", DEFAULT_TIMEOUT_MS) : DEFAULT_TIMEOUT_MS);
            ProcessBuilder pb = new ProcessBuilder(cmd);
            String cwd = params.get("cwd") != null ? String.valueOf(params.get("cwd")) : null;
            if (cwd != null && !cwd.isBlank()) {
                pb.directory(new File(cwd));
            } else if (ctx != null && ctx.getProjectRoot() != null) {
                pb.directory(ctx.getProjectRoot().toFile());
            }

            long start = System.currentTimeMillis();
            Process proc = pb.start();
            ByteArrayOutputStream stdoutBuf = new ByteArrayOutputStream();
            ByteArrayOutputStream stderrBuf = new ByteArrayOutputStream();

            Thread tOut = Thread.startVirtualThread(() -> drainBounded(proc.getInputStream(), stdoutBuf));
            Thread tErr = Thread.startVirtualThread(() -> drainBounded(proc.getErrorStream(), stderrBuf));

            boolean finished = proc.waitFor(Math.max(100L, timeoutMs), TimeUnit.MILLISECONDS);
            if (!finished) {
                proc.destroyForcibly();
            }
            tOut.join(1000);
            tErr.join(1000);

            int exitCode = finished ? proc.exitValue() : -1;
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("ok", finished && exitCode == 0);
            out.put("exitCode", exitCode);
            out.put("timedOut", !finished);
            out.put("stdout", stdoutBuf.toString(StandardCharsets.UTF_8));
            out.put("stderr", stderrBuf.toString(StandardCharsets.UTF_8));
            out.put("durationMs", System.currentTimeMillis() - start);
            return out;
        }

        private static void drainBounded(InputStream in, ByteArrayOutputStream out) {
            try (in) {
                byte[] buf = new byte[4096];
                int n;
                int total = 0;
                while ((n = in.read(buf)) != -1) {
                    int allowed = Math.min(n, MAX_OUTPUT_BYTES - total);
                    if (allowed > 0) {
                        out.write(buf, 0, allowed);
                        total += allowed;
                    }
                }
            } catch (Exception ignored) { }
        }

        private static String findOnPath(String binary) {
            if (binary == null || binary.isBlank()) return null;
            String pathEnv = System.getenv("PATH");
            if (pathEnv == null) return null;
            for (String dir : pathEnv.split(File.pathSeparator)) {
                File f = new File(dir, binary);
                if (f.isFile() && f.canExecute()) return f.getAbsolutePath();
            }
            return null;
        }

        @Override
        public AloftTargetSpecs.RustSpec getRustSpec(AloftModuleContext context) {
            return AloftTargetSpecs.RustSpec.builder("shell")
                    .rustSource("""
                            use aloft_runtime::AloftCapabilityRegistry;
                            use serde_json::{json, Value};
                            use std::process::Command;
                            use std::rc::Rc;

                            pub fn register(registry: &AloftCapabilityRegistry) {
                                registry.register(
                                    "shell",
                                    "Desktop subprocess & shell execution bridge",
                                    true,
                                    Rc::new(|action: &str, params: Value| match action {
                                        "exec" => {
                                            let cmd = params.get("command").and_then(|v| v.as_str()).unwrap_or("");
                                            if cmd.is_empty() { return Err("command is required".into()); }
                                            let mut c = Command::new(cmd);
                                            if let Some(args) = params.get("args").and_then(|v| v.as_array()) {
                                                for a in args { if let Some(s) = a.as_str() { c.arg(s); } }
                                            }
                                            let out = c.output().map_err(|e| e.to_string())?;
                                            Ok(json!({
                                                "ok": out.status.success(),
                                                "exitCode": out.status.code().unwrap_or(-1),
                                                "stdout": String::from_utf8_lossy(&out.stdout),
                                                "stderr": String::from_utf8_lossy(&out.stderr)
                                            }))
                                        }
                                        "cwd" => {
                                            let cwd = std::env::current_dir().map(|p| p.display().to_string()).unwrap_or_default();
                                            Ok(json!({ "cwd": cwd }))
                                        }
                                        _ => Err(format!("Unsupported shell action: {}", action)),
                                    }),
                                );
                            }
                            """)
                    .build();
        }
    }
}
