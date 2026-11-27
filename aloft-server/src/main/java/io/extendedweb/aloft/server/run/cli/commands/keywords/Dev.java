package io.extendedweb.aloft.server.run.cli.commands.keywords;

import com.fortrow.jflux.todash.__;
import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.server.base.http.debug.DebugServer;
import io.extendedweb.aloft.server.compiler.compile.base.AloftCompiler;
import io.extendedweb.aloft.server.run.cli.Help;
import io.extendedweb.aloft.server.run.cli.commands.base.Command;
import io.extendedweb.aloft.server.run.cli.commands.base.HandlesCommands;

import java.io.File;

/**
 * CLI command {@code aloft dev [--port 8181] [--config settings.json] [--src src/]}
 * that auto-discovers {@code settings.json} (or {@code src/}), starts {@link DebugServer}
 * with live file-watching hot reload ({@code /__aloft/hmr}), and keeps running until interrupted.
 */
public class Dev extends HandlesCommands {

    public Dev(Command command) {
        super(command);
    }

    @Override
    public void run() {
        int port = 8181;
        if (!__.empty(flagValue("port"))) {
            try {
                port = Integer.parseInt(flagValue("port"));
                if (port <= 0) command.exit("Invalid port [--port] value.", 1);
            } catch (Exception e) {
                command.exit("Invalid port [--port] value.", 1);
            }
        }

        String configPath = flagValue("config");
        String srcPath = flagValue("src");
        File cwd = new File(System.getProperty("user.dir"));

        File resolvedConfig = resolveConfig(configPath, cwd);
        try {
            AloftCompiler compiler;
            if (resolvedConfig != null && resolvedConfig.exists()) {
                __.printPrettyLn("Loading project config: " + resolvedConfig.getAbsolutePath(), __.TextColor.BLUE);
                AppConfig cfg = new AppConfig(resolvedConfig.getAbsolutePath());
                compiler = new AloftCompiler(cfg, true);
            } else {
                File resolvedSrc = (srcPath != null && !srcPath.isBlank()) ? new File(srcPath) : new File(cwd, "src");
                if (!resolvedSrc.exists()) {
                    command.exit("Could not find settings.json or src/ in " + cwd.getAbsolutePath()
                            + ". Run 'aloft new <AppName>' or pass --config / --src.", 1);
                    return;
                }
                __.printPrettyLn("Compiling source directory: " + resolvedSrc.getAbsolutePath(), __.TextColor.BLUE);
                compiler = resolvedSrc.isDirectory()
                        ? new AloftCompiler(resolvedSrc.getAbsolutePath(), true)
                        : new AloftCompiler(resolvedSrc, true);
            }

            if (compiler.hasErrors()) {
                for (String err : compiler.getErrors()) {
                    System.err.println("[dev] " + err);
                }
            }

            DebugServer server = new DebugServer(compiler, port, hasFlag("secure"), !hasFlag("public"));
            Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
            __.printPrettyLn("Hot reload active (/__aloft/hmr). Press Ctrl+C to stop.", __.TextColor.GREEN);
            Thread.currentThread().join();
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            command.exit("Failed to start dev server: " + e.getMessage(), 1);
        }
    }

    public static File resolveConfig(String explicit, File baseDir) {
        if (explicit != null && !explicit.isBlank()) return new File(explicit);
        File settings = new File(baseDir, "settings.json");
        if (settings.exists()) return settings;
        File legacy = new File(baseDir, "my-project.json");
        if (legacy.exists()) return legacy;
        return null;
    }

    @Override
    public Help help() {
        return null;
    }
}
