package io.extendedweb.aloft.server.run.cli.commands.keywords;

import com.fortrow.jflux.db.Db;
import com.fortrow.jflux.todash.__;
import io.extendedweb.aloft.lib._AloftModel;
import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.server.compiler.compile.base.AloftCompiler;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ModelAloftObject;
import io.extendedweb.aloft.server.db.AloftMigrationManager;
import io.extendedweb.aloft.server.run.cli.Help;
import io.extendedweb.aloft.server.run.cli.commands.base.Command;
import io.extendedweb.aloft.server.run.cli.commands.base.HandlesCommands;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * CLI command supporting versioned schema migrations via {@link AloftMigrationManager}:
 * <ul>
 *   <li>{@code aloft migrate [up] --config <project.json> [--src <src-dir>]}</li>
 *   <li>{@code aloft migrate status --config <project.json> [--src <src-dir>]}</li>
 *   <li>{@code aloft migrate rollback [--steps N] --config <project.json>}</li>
 * </ul>
 */
public class Migrate extends HandlesCommands {

    public static final class MigrationResult {
        private final List<String> migratedTables;
        private final List<String> skippedTables;
        private final List<String> droppedTables;
        private final List<String> appliedVersions;
        private final List<AloftMigrationManager.ModelMigrationStatus> statuses;
        private final List<String> errors;

        public MigrationResult(List<String> migratedTables, List<String> errors) {
            this(migratedTables, List.of(), List.of(), List.of(), List.of(), errors);
        }

        public MigrationResult(
                List<String> migratedTables,
                List<String> skippedTables,
                List<String> droppedTables,
                List<String> appliedVersions,
                List<AloftMigrationManager.ModelMigrationStatus> statuses,
                List<String> errors
        ) {
            this.migratedTables = Collections.unmodifiableList(new ArrayList<>(migratedTables));
            this.skippedTables = Collections.unmodifiableList(new ArrayList<>(skippedTables));
            this.droppedTables = Collections.unmodifiableList(new ArrayList<>(droppedTables));
            this.appliedVersions = Collections.unmodifiableList(new ArrayList<>(appliedVersions));
            this.statuses = Collections.unmodifiableList(new ArrayList<>(statuses));
            this.errors = Collections.unmodifiableList(new ArrayList<>(errors));
        }

        public List<String> getMigratedTables() { return migratedTables; }
        public List<String> getSkippedTables() { return skippedTables; }
        public List<String> getDroppedTables() { return droppedTables; }
        public List<String> getAppliedVersions() { return appliedVersions; }
        public List<AloftMigrationManager.ModelMigrationStatus> getStatuses() { return statuses; }
        public List<String> getErrors() { return errors; }
        public int getMigratedCount() { return migratedTables.size(); }
        public boolean isSuccess() { return errors.isEmpty(); }
    }

    public Migrate(Command command) {
        super(command);
    }

    @Override
    public void run() {
        String subcmd = (command.getBase() != null && command.getBase().getValue() != null)
                ? command.getBase().getValue().trim().toLowerCase(Locale.ROOT)
                : "";
        if (subcmd.isEmpty()) subcmd = "up";

        String configPath = flagValue("config");
        if (configPath == null || configPath.isBlank()) {
            File auto = Dev.resolveConfig(null, new File(System.getProperty("user.dir")));
            if (auto != null && auto.exists()) configPath = auto.getAbsolutePath();
            else requiredFlag("config");
        }
        String srcPath = flagValue("src");

        switch (subcmd) {
            case "status" -> {
                __.printPrettyLn("Checking Aloft migration status...", __.TextColor.BLUE);
                MigrationResult result = runStatus(configPath, srcPath);
                if (!result.isSuccess()) {
                    for (String err : result.getErrors()) System.err.println("[migrate status] " + err);
                    command.exit("Migration status failed.", 1);
                    return;
                }
                for (AloftMigrationManager.ModelMigrationStatus st : result.getStatuses()) {
                    String badge = switch (st.state()) {
                        case APPLIED -> "[APPLIED  batch=" + st.batch() + " " + st.version() + "]";
                        case MODIFIED -> "[MODIFIED prev=" + st.version() + "]";
                        case PENDING -> "[PENDING]";
                    };
                    __.printPrettyLn("  " + badge + " " + st.modelName() + " -> " + st.tableName(),
                            st.state() == AloftMigrationManager.StatusState.APPLIED ? __.TextColor.GREEN : __.TextColor.YELLOW);
                }
            }
            case "rollback", "down" -> {
                int steps = 1;
                String stepsStr = flagValue("steps");
                if (stepsStr != null && !stepsStr.isBlank()) {
                    try { steps = Math.max(1, Integer.parseInt(stepsStr.trim())); } catch (NumberFormatException ignored) { }
                }
                __.printPrettyLn("Rolling back last " + steps + " migration batch(es)...", __.TextColor.BLUE);
                MigrationResult result = runRollback(configPath, steps);
                if (!result.isSuccess()) {
                    for (String err : result.getErrors()) System.err.println("[migrate rollback] " + err);
                    command.exit("Migration rollback failed.", 1);
                    return;
                }
                if (result.getAppliedVersions().isEmpty()) {
                    __.printPrettyLn("Nothing to roll back.", __.TextColor.YELLOW);
                } else {
                    __.printPrettyLn("Rolled back " + result.getAppliedVersions().size()
                            + " migration(s); dropped table(s): " + String.join(", ", result.getDroppedTables()),
                            __.TextColor.GREEN);
                }
            }
            default -> {
                __.printPrettyLn("Running Aloft versioned model migrations...", __.TextColor.BLUE);
                MigrationResult result = runMigration(configPath, srcPath);
                if (!result.isSuccess()) {
                    for (String err : result.getErrors()) System.err.println("[migrate] " + err);
                    command.exit("Migration failed with " + result.getErrors().size() + " error(s).", 1);
                    return;
                }
                __.printPrettyLn("Migrations complete! Applied " + result.getMigratedCount() + " table(s)"
                        + (result.getMigratedTables().isEmpty() ? "" : ": " + String.join(", ", result.getMigratedTables()))
                        + (result.getSkippedTables().isEmpty() ? "" : " (skipped unchanged: " + String.join(", ", result.getSkippedTables()) + ")"),
                        __.TextColor.GREEN);
            }
        }
    }

    /** Runs versioned {@code up} migrations for all compiled models. */
    public static MigrationResult runMigration(String configPath, String srcPath) {
        List<String> migrated = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        List<String> versions = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        AppConfig appConfig = null;
        try {
            File configFile = validateConfigFile(configPath, errors);
            if (configFile == null) return new MigrationResult(migrated, errors);

            appConfig = new AppConfig(configFile.getAbsolutePath());
            AloftCompiler compiler = compileModels(appConfig, configFile, srcPath, errors);
            if (compiler == null) return new MigrationResult(migrated, errors);

            Collection<ModelAloftObject> models = compiler.getRegister().getAllModels();
            if (models.isEmpty()) {
                __.printPrettyLn("No models found to migrate.", __.TextColor.YELLOW);
                return new MigrationResult(migrated, skipped, List.of(), versions, List.of(), errors);
            }

            Map<Db, List<_AloftModel>> grouped = groupModelsByDb(models, appConfig, errors);
            for (Map.Entry<Db, List<_AloftModel>> entry : grouped.entrySet()) {
                AloftMigrationManager.UpReport report = AloftMigrationManager.migrateUp(entry.getValue(), entry.getKey());
                migrated.addAll(report.migratedTables());
                skipped.addAll(report.skippedTables());
                versions.addAll(report.appliedVersions());
                for (String t : report.migratedTables()) {
                    __.printPrettyLn("  ✓ Migrated table '" + t + "' (batch " + report.batch() + ")", __.TextColor.GREEN);
                }
            }
        } catch (Exception e) {
            errors.add(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        } finally {
            if (appConfig != null) appConfig.closeDbs();
        }
        return new MigrationResult(migrated, skipped, List.of(), versions, List.of(), errors);
    }

    /** Computes applied/pending/modified migration status across all compiled models. */
    public static MigrationResult runStatus(String configPath, String srcPath) {
        List<AloftMigrationManager.ModelMigrationStatus> statuses = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        AppConfig appConfig = null;
        try {
            File configFile = validateConfigFile(configPath, errors);
            if (configFile == null) return new MigrationResult(List.of(), errors);

            appConfig = new AppConfig(configFile.getAbsolutePath());
            AloftCompiler compiler = compileModels(appConfig, configFile, srcPath, errors);
            if (compiler == null) return new MigrationResult(List.of(), errors);

            Collection<ModelAloftObject> models = compiler.getRegister().getAllModels();
            Map<Db, List<_AloftModel>> grouped = groupModelsByDb(models, appConfig, errors);
            for (Map.Entry<Db, List<_AloftModel>> entry : grouped.entrySet()) {
                statuses.addAll(AloftMigrationManager.status(entry.getValue(), entry.getKey()));
            }
        } catch (Exception e) {
            errors.add(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        } finally {
            if (appConfig != null) appConfig.closeDbs();
        }
        return new MigrationResult(List.of(), List.of(), List.of(), List.of(), statuses, errors);
    }

    /** Rolls back the last {@code steps} migration batches on the default database connection. */
    public static MigrationResult runRollback(String configPath, int steps) {
        List<String> dropped = new ArrayList<>();
        List<String> reverted = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        AppConfig appConfig = null;
        try {
            File configFile = validateConfigFile(configPath, errors);
            if (configFile == null) return new MigrationResult(List.of(), errors);

            appConfig = new AppConfig(configFile.getAbsolutePath());
            Db db = appConfig.getDefaultDb();
            if (db == null) {
                errors.add("No default database connection configured in " + configFile.getName() + ".");
                return new MigrationResult(List.of(), errors);
            }
            AloftMigrationManager.RollbackReport report = AloftMigrationManager.rollback(db, steps);
            dropped.addAll(report.droppedTables());
            reverted.addAll(report.revertedVersions());
        } catch (Exception e) {
            errors.add(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        } finally {
            if (appConfig != null) appConfig.closeDbs();
        }
        return new MigrationResult(List.of(), List.of(), dropped, reverted, List.of(), errors);
    }

    private static File validateConfigFile(String configPath, List<String> errors) {
        if (configPath == null || configPath.isBlank()) {
            errors.add("Missing required --config path.");
            return null;
        }
        File configFile = new File(configPath);
        if (!configFile.exists()) {
            errors.add("Configuration file not found: " + configFile.getAbsolutePath());
            return null;
        }
        return configFile;
    }

    private static AloftCompiler compileModels(AppConfig appConfig, File configFile, String srcPath, List<String> errors) {
        AloftCompiler compiler;
        if (srcPath != null && !srcPath.isBlank()) {
            File src = new File(srcPath);
            if (!src.exists()) {
                errors.add("Source path does not exist: " + src.getAbsolutePath());
                return null;
            }
            compiler = src.isDirectory()
                    ? new AloftCompiler(src.getAbsolutePath(), false)
                    : new AloftCompiler(src, false);
        } else if (appConfig.getEntryPoint() != null) {
            compiler = new AloftCompiler(appConfig, false);
        } else {
            errors.add("No --src path provided and no 'project-file' configured in " + configFile.getName() + ".");
            return null;
        }
        if (compiler.hasErrors()) {
            errors.addAll(compiler.getErrors());
            return null;
        }
        return compiler;
    }

    private static Map<Db, List<_AloftModel>> groupModelsByDb(Collection<ModelAloftObject> models, AppConfig appConfig, List<String> errors) {
        Map<Db, List<_AloftModel>> grouped = new LinkedHashMap<>();
        for (ModelAloftObject modelObj : models) {
            String connName = modelObj.connectionName();
            Db db = appConfig.db(connName);
            if (db == null) db = appConfig.getDefaultDb();
            if (db == null) {
                errors.add("No database connection configured for model '" + modelObj.modelName()
                        + "' (connection='" + connName + "').");
                continue;
            }
            grouped.computeIfAbsent(db, k -> new ArrayList<>()).add(modelObj.buildModel(db));
        }
        return grouped;
    }

    @Override
    public Help help() {
        return null;
    }
}
