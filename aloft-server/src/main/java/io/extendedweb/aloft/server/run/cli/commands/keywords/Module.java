package io.extendedweb.aloft.server.run.cli.commands.keywords;

import com.fortrow.jflux.todash.__;
import io.extendedweb.aloft.lib.modules.AloftModuleRegistry;
import io.extendedweb.aloft.server.modules.AloftPackageManager;
import io.extendedweb.aloft.server.run.cli.Help;
import io.extendedweb.aloft.server.run.cli.commands.base.Command;
import io.extendedweb.aloft.server.run.cli.commands.base.HandlesCommands;

import java.nio.file.Path;

/**
 * CLI command {@code aloft module <new|list> [--name @scope/pkg] [--type aloft|java|hybrid] [--out dir]}.
 */
public class Module extends HandlesCommands {

    public Module(Command command) {
        super(command);
    }

    @Override
    public void run() {
        String sub = command.getBase() != null ? command.getBase().getValue() : null;
        if (sub == null || sub.isBlank() || "list".equalsIgnoreCase(sub)) {
            listModules();
            return;
        }
        if ("new".equalsIgnoreCase(sub) || "init".equalsIgnoreCase(sub)) {
            String name = flagValue("name");
            String type = flagValue("type");
            String out = flagValue("out");
            Path outPath = (out != null && !out.isBlank()) ? Path.of(out) : null;
            try {
                Path created = AloftPackageManager.scaffoldModule(name, type, outPath);
                __.printPrettyLn("Created Aloft module at " + created, __.TextColor.GREEN);
            } catch (Exception e) {
                command.exit("Failed to create module: " + e.getMessage(), 1);
            }
            return;
        }
        command.exit("Unknown module subcommand '" + sub + "'. Use: aloft module new | aloft module list", 1);
    }

    private void listModules() {
        try {
            Path cwd = Path.of(System.getProperty("user.dir"));
            AloftModuleRegistry reg = AloftPackageManager.inspectModules(cwd);
            if (reg.getLoadedModules().isEmpty()) {
                __.printPrettyLn("No Aloft modules loaded in " + cwd, __.TextColor.YELLOW);
                return;
            }
            __.printPrettyLn("Loaded Aloft modules (" + reg.getLoadedModules().size() + "):", __.TextColor.BLUE);
            for (AloftModuleRegistry.LoadedModule lm : reg.getLoadedModules()) {
                String kind = lm.isPureAloft() ? "aloft" : "java/hybrid";
                __.printPrettyLn("  • " + lm.metadata().getId() + "@" + lm.metadata().getVersion() + " [" + kind + "] — " + lm.metadata().getDescription(), __.TextColor.GREEN);
            }
        } catch (Exception e) {
            command.exit("Failed to inspect modules: " + e.getMessage(), 1);
        }
    }

    @Override
    public Help help() {
        return null;
    }
}
