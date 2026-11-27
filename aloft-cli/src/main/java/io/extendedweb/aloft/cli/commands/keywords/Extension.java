package io.extendedweb.aloft.cli.commands.keywords;

import io.extendedweb.aloft.cli.Help;
import io.extendedweb.aloft.cli.commands.base.Arg;
import io.extendedweb.aloft.cli.commands.base.Command;
import io.extendedweb.aloft.cli.commands.base.HandlesCommands;
import io.extendedweb.aloft.cli.config.AppConfig;

public class Extension extends HandlesCommands {

    public Extension(Command command, AppConfig config) {
        super(command, config);
    }

    @Override
    public void run(AppConfig config) {
        Arg framework = orRequiredFlag("vue");
        Arg function = orRequiredFlag("create-template", "build-extension");
        Arg name = requiredFlag("name");
        Arg element = requiredFlag("element");
        System.out.println("Creating new project in directory './" + command.getBase().getValue() + "'...");
        config.setPackageName(flagValue("group-id") + "." + command.getBase().getValue());
        config.createTemplate(command.getBase().getValue(), flagValue("group-id"));
        config.createProjectDirs();
        System.out.println("Project '" + command.getBase().getValue() + "' created successfully!");
    }

    @Override
    public Help help() {
        return null;
    }

}
