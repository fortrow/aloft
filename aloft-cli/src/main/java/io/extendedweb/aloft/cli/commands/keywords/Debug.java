package io.extendedweb.aloft.cli.commands.keywords;

import io.extendedweb.aloft.cli.Help;
import io.extendedweb.aloft.cli.commands.base.Command;
import io.extendedweb.aloft.cli.commands.base.HandlesCommands;
import io.extendedweb.aloft.cli.config.AppConfig;
import com.fortrow.jflux.shell.CommandResult;
import com.fortrow.jflux.shell.Shell;
import com.fortrow.jflux.todash.__;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;
import java.util.Scanner;

public class Debug extends HandlesCommands {

    public Debug(Command command, AppConfig config) {
        super(command, config);
    }

    @Override
    public void run(AppConfig config) {
        File dot = new File(".");
        if (!dot.exists()) {
            File cwd = new File("");
            String fullPath = cwd.getAbsolutePath();
            if (fullPath.contains("/src/")) {
                String[] parts = fullPath.split("/src/");
                String path = "";
                for(int i=0; i<parts.length; i++) {
                    if(i == parts.length - 1) break;
                    path += parts[i] + "/src/";
                }
                String _dot = path + ".adir";
                dot = new File(_dot);
                if (!dot.exists()) command.exit("Could not find the aloft project from this directory.", 1);
            } else {
                dot = new File("src/.adir");
                if (!dot.exists()) command.exit("Could not find the aloft project from this directory.", 1);
            }
        }
        try {
            Scanner scnr = new Scanner(dot);
            String src = "";
            String project = "";
            for (int i = 0; i < 3; i++) {
                if (!scnr.hasNextLine()) break;
                String line = scnr.nextLine();
                if (i == 1) project = line;
                if (i == 2) src = line;
            }
            if (!__.empty(src) && !__.empty(project)) {
                try {
                    CommandResult result = Shell.execute(List.of("aloft-server", "debug", "--src", src, "--config", project));
                    if (!__.empty(result.stdout())) System.out.println(result.stdout());
                    if (!__.empty(result.stderr())) System.err.println(result.stderr());
                    __.printPrettyLn("Exit code: " + result.exitCode(), __.TextColor.YELLOW);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            } else {
                command.exit("Corrupt .adir file.", 1);
            }
        } catch (FileNotFoundException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public Help help() {
        return null;
    }

}