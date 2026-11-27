package io.extendedweb.aloft.server.run.cli.commands.keywords;

import com.fortrow.jflux.db.Db;
import com.fortrow.jflux.todash.__;
import io.extendedweb.aloft.lib._AloftModel;
import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.server.compiler.compile.base.AloftCompiler;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ModelAloftObject;
import io.extendedweb.aloft.server.run.cli.Help;
import io.extendedweb.aloft.server.run.cli.commands.base.Command;
import io.extendedweb.aloft.server.run.cli.commands.base.HandlesCommands;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * CLI command {@code aloft migrate --config <project.json> [--src <src-dir>]}
 * that compiles Aloft {@code model} declarations and runs schema migrations
 * via JFlux 1.2.1 ({@link _AloftModel#migrate(Db)}).
 */
public class Migrate extends HandlesCommands {

    public static final class MigrationResult {
        private final List<String> migratedTables;
        private final List<String> errors;

        public MigrationResult(List<String> migratedTables, List<String> errors) {
            this.migratedTables = Collections.unmodifiableList(new ArrayList<>(migratedTables));
            this.errors = Collections.unmodifiableList(new ArrayList<>(errors));
        }

        public List<String> getMigratedTables() { return migratedTables; }
        public List<String> getErrors() { return errors; }
        public int getMigratedCount() { return migratedTables.size(); }
        public boolean isSuccess() { return errors.isEmpty(); }
    }

    public Migrate(Command command) {
        super(command);
    }

    @Override
    public void run() {
        String configPath = flagValue("config");
        if (configPath == null || configPath.isBlank()) {
            File auto = Dev.resolveConfig(null, new File(System.getProperty("user.dir")));
            if (auto != null && auto.exists()) configPath = auto.getAbsolutePath();
            else requiredFlag("config");
        }
        String srcPath = flagValue("src");

        __.printPrettyLn("Running Aloft model migrations...", __.TextColor.BLUE);
        MigrationResult result = runMigration(configPath, srcPath);
        if (!result.isSuccess()) {
            for (String err : result.getErrors()) {
                System.err.println("[migrate] " + err);
            }
            command.exit("Migration failed with " + result.getErrors().size() + " error(s).", 1);
            return;
        }
        __.printPrettyLn("Migrations complete! Migrated " + result.getMigratedCount() + " table(s): "
                + String.join(", ", result.getMigratedTables()), __.TextColor.GREEN);
    }

    /**
     * Executes migrations for all compiled {@code model} definitions against the JFlux 1.2.1
     * database connections configured in {@code configPath}.
     *
     * @param configPath path to the project JSON configuration file (required)
     * @param srcPath    optional path to an {@code .aloft} source directory or entry file;
     *                   when null/blank, falls back to {@code project-file} in the config
     */
    public static MigrationResult runMigration(String configPath, String srcPath) {
        List<String> migrated = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        if (configPath == null || configPath.isBlank()) {
            errors.add("Missing required --config path.");
            return new MigrationResult(migrated, errors);
        }
        File configFile = new File(configPath);
        if (!configFile.exists()) {
            errors.add("Configuration file not found: " + configFile.getAbsolutePath());
            return new MigrationResult(migrated, errors);
        }

        AppConfig appConfig = null;
        try {
            appConfig = new AppConfig(configFile.getAbsolutePath());

            AloftCompiler compiler;
            if (srcPath != null && !srcPath.isBlank()) {
                File src = new File(srcPath);
                if (!src.exists()) {
                    errors.add("Source path does not exist: " + src.getAbsolutePath());
                    return new MigrationResult(migrated, errors);
                }
                compiler = src.isDirectory()
                        ? new AloftCompiler(src.getAbsolutePath(), false)
                        : new AloftCompiler(src, false);
            } else if (appConfig.getEntryPoint() != null) {
                compiler = new AloftCompiler(appConfig, false);
            } else {
                errors.add("No --src path provided and no 'project-file' configured in " + configFile.getName() + ".");
                return new MigrationResult(migrated, errors);
            }

            if (compiler.hasErrors()) {
                errors.addAll(compiler.getErrors());
                return new MigrationResult(migrated, errors);
            }

            Collection<ModelAloftObject> models = compiler.getRegister().getAllModels();
            if (models.isEmpty()) {
                __.printPrettyLn("No models found to migrate.", __.TextColor.YELLOW);
                return new MigrationResult(migrated, errors);
            }

            for (ModelAloftObject modelObj : models) {
                String connName = modelObj.connectionName();
                Db db = appConfig.db(connName);
                if (db == null) {
                    db = appConfig.getDefaultDb();
                }
                if (db == null) {
                    errors.add("No database connection configured for model '" + modelObj.modelName()
                            + "' (connection='" + connName + "').");
                    continue;
                }
                _AloftModel runtimeModel = modelObj.buildModel(db);
                runtimeModel.migrate(db);
                migrated.add(runtimeModel.getTableName());
                __.printPrettyLn("  ✓ Migrated table '" + runtimeModel.getTableName()
                        + "' (" + runtimeModel.getAllColumnNames().length + " columns) on connection '"
                        + connName + "'", __.TextColor.GREEN);
            }
        } catch (Exception e) {
            errors.add(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        } finally {
            if (appConfig != null) {
                appConfig.closeDbs();
            }
        }

        return new MigrationResult(migrated, errors);
    }

    @Override
    public Help help() {
        return null;
    }
}
