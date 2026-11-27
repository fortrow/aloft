package io.extendedweb.aloft.server.run.cli.config;

import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.server.run.cli.fs.FileSystem;
//import io.extendedweb.aloft.server.run.cli.project.AloftProject;


public class ConfigLoader {

//    private AloftProject project;
    private FileSystem fs;

    public ConfigLoader(FileSystem fs) {
        this.fs = fs;
    }

    public AppConfig getConfig() {
        return null;
    }

}
