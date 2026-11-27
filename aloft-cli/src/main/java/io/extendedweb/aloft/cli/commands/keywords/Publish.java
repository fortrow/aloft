package io.extendedweb.aloft.cli.commands.keywords;

import io.extendedweb.aloft.cli.Help;
import io.extendedweb.aloft.cli.commands.base.Command;
import io.extendedweb.aloft.cli.commands.base.HandlesCommands;
import io.extendedweb.aloft.cli.config.AppConfig;
import com.fortrow.jflux.todash.__;

import java.util.Scanner;

public class Publish extends HandlesCommands {

    public Publish(Command command, AppConfig config) {
        super(command, config);
    }

    @Override
    public void run(AppConfig config) {
        Scanner scnr = new Scanner(System.in);
        __.printPrettyLn(" -- PUBLISH PROJECT -- \n");
    }

    @Override
    public Help help() {
        return null;
    }

}
