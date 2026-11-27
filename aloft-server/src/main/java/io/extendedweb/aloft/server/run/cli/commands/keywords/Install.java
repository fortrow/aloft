package io.extendedweb.aloft.server.run.cli.commands.keywords;

import com.fortrow.jflux.todash.__;
import io.extendedweb.aloft.server.modules.AloftPackageManager;
import io.extendedweb.aloft.server.run.cli.Help;
import io.extendedweb.aloft.server.run.cli.commands.base.Command;
import io.extendedweb.aloft.server.run.cli.commands.base.HandlesCommands;

import java.nio.file.Path;

/**
 * CLI command {@code aloft install} — installs configured modules into {@code aloft_modules/} and writes {@code aloft-lock.json}.
 */
public class Install extends HandlesCommands {

    public Install(Command command) {
        super(command);
    }

    @Override
    public void run() {
        Path cwd = Path.of(System.getProperty("user.dir"));
        try {
            AloftPackageManager.InstallReport rep = AloftPackageManager.installModules(cwd);
            __.printPrettyLn("Aloft module install complete -> " + rep.lockFilePath().getFileName(), __.TextColor.GREEN);
            for (String id : rep.installed()) __.printPrettyLn("  ✓ installed: " + id, __.TextColor.GREEN);
            for (String id : rep.builtins()) __.printPrettyLn("  ✓ built-in: " + id, __.TextColor.CYAN);
            for (String id : rep.deferredRemote()) __.printPrettyLn("  • remote registry fetch deferred: " + id, __.TextColor.YELLOW);
        } catch (Exception e) {
            command.exit("Failed to install modules: " + e.getMessage(), 1);
        }
    }

    @Override
    public Help help() {
        return null;
    }
}
