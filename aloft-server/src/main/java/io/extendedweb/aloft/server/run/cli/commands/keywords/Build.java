package io.extendedweb.aloft.server.run.cli.commands.keywords;

import com.fortrow.jflux.todash.__;
import io.extendedweb.aloft.server.compiler.codegen.AloftBuildOrchestrator;
import io.extendedweb.aloft.server.run.cli.Help;
import io.extendedweb.aloft.server.run.cli.commands.base.Command;
import io.extendedweb.aloft.server.run.cli.commands.base.HandlesCommands;

import java.util.ArrayList;
import java.util.List;

/**
 * CLI command {@code aloft build [--config settings.json] [--src src/] [--targets backend,web,docker,desktop,android,ios] [--out dist]}.
 */
public class Build extends HandlesCommands {

    public Build(Command command) {
        super(command);
    }

    @Override
    public void run() {
        String configPath = flagValue("config");
        String srcPath = flagValue("src");
        if ((configPath == null || configPath.isBlank()) && (srcPath == null || srcPath.isBlank())) {
            java.io.File auto = Dev.resolveConfig(null, new java.io.File(System.getProperty("user.dir")));
            if (auto != null && auto.exists()) {
                configPath = auto.getAbsolutePath();
            } else if (new java.io.File("src").isDirectory()) {
                srcPath = new java.io.File("src").getAbsolutePath();
            }
        }
        String targetsRaw = flagValue("targets");
        String outDir = flagValue("out");
        boolean doPackage = hasFlag("package");

        List<String> targets = new ArrayList<>();
        if (targetsRaw != null && !targetsRaw.isBlank()) {
            for (String t : targetsRaw.split(",")) {
                if (!t.isBlank()) targets.add(t.trim());
            }
        }

        __.printPrettyLn("Compiling Aloft project" + (doPackage ? " (with --package)" : "") + "...", __.TextColor.BLUE);
        AloftBuildOrchestrator.BuildReport report = AloftBuildOrchestrator.build(configPath, srcPath, targets, outDir, doPackage);
        if (!report.isSuccess()) {
            for (String err : report.getErrors()) {
                System.err.println("[build] " + err);
            }
            command.exit("Build failed with " + report.getErrors().size() + " error(s).", 1);
            return;
        }
        report.getArtifactsByTarget().forEach((target, files) ->
                __.printPrettyLn("  ✓ " + target + ": " + files.size() + " file(s)", __.TextColor.GREEN));
        for (var pkg : report.getPackagedArtifacts()) {
            __.printPrettyLn("  ★ packaged: " + pkg.toAbsolutePath(), __.TextColor.GREEN);
        }
        for (String note : report.getNotes()) {
            __.printPrettyLn("  • " + note, __.TextColor.YELLOW);
        }
    }

    @Override
    public Help help() {
        return null;
    }
}
