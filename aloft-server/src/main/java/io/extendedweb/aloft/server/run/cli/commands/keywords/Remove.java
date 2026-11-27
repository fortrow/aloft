package io.extendedweb.aloft.server.run.cli.commands.keywords;

import com.fortrow.jflux.todash.__;
import io.extendedweb.aloft.server.modules.AloftPackageManager;
import io.extendedweb.aloft.server.run.cli.Help;
import io.extendedweb.aloft.server.run.cli.commands.base.Command;
import io.extendedweb.aloft.server.run.cli.commands.base.HandlesCommands;

import java.nio.file.Path;

/**
 * CLI command {@code aloft remove <module-id>}.
 */
public class Remove extends HandlesCommands {

    public Remove(Command command) {
        super(command);
    }

    @Override
    public void run() {
        String id = command.getBase() != null ? command.getBase().getValue() : null;
        if (id == null || id.isBlank()) id = flagValue("name");
        if (id == null || id.isBlank()) {
            command.exit("Usage: aloft remove <module-id>", 1);
            return;
        }
        Path cwd = Path.of(System.getProperty("user.dir"));
        try {
            AloftPackageManager.InstallReport rep = AloftPackageManager.removeModule(cwd, id);
            __.printPrettyLn("Removed module '" + id + "' -> updated settings.json & " + rep.lockFilePath().getFileName(), __.TextColor.GREEN);
        } catch (Exception e) {
            command.exit("Failed to remove module: " + e.getMessage(), 1);
        }
    }

    @Override
    public Help help() {
        return null;
    }
}
