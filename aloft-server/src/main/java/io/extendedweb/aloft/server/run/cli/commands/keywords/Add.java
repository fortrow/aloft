package io.extendedweb.aloft.server.run.cli.commands.keywords;

import com.fortrow.jflux.todash.__;
import io.extendedweb.aloft.server.modules.AloftPackageManager;
import io.extendedweb.aloft.server.run.cli.Help;
import io.extendedweb.aloft.server.run.cli.commands.base.Command;
import io.extendedweb.aloft.server.run.cli.commands.base.HandlesCommands;

import java.nio.file.Path;

/**
 * CLI command {@code aloft add <module-path|jar|@scope/pkg> [--name <id>]}.
 */
public class Add extends HandlesCommands {

    public Add(Command command) {
        super(command);
    }

    @Override
    public void run() {
        String spec = command.getBase() != null ? command.getBase().getValue() : null;
        if (spec == null || spec.isBlank()) spec = flagValue("path");
        if (spec == null || spec.isBlank()) spec = flagValue("name");
        if (spec == null || spec.isBlank()) {
            command.exit("Usage: aloft add <./local-module | ./mod.jar | @extendedweb/websockets>", 1);
            return;
        }
        String alias = flagValue("name");
        Path cwd = Path.of(System.getProperty("user.dir"));
        try {
            AloftPackageManager.InstallReport rep = AloftPackageManager.addModule(cwd, spec, alias);
            __.printPrettyLn("Added module '" + spec + "' -> updated settings.json & " + rep.lockFilePath().getFileName(), __.TextColor.GREEN);
            for (String id : rep.installed()) __.printPrettyLn("  ✓ installed: " + id, __.TextColor.GREEN);
            for (String id : rep.builtins()) __.printPrettyLn("  ✓ built-in: " + id, __.TextColor.CYAN);
            for (String id : rep.deferredRemote()) __.printPrettyLn("  • recorded remote package (online registry fetch deferred): " + id, __.TextColor.YELLOW);
        } catch (Exception e) {
            command.exit("Failed to add module: " + e.getMessage(), 1);
        }
    }

    @Override
    public Help help() {
        return null;
    }
}
