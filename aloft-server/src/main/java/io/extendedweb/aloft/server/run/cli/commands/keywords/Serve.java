package io.extendedweb.aloft.server.run.cli.commands.keywords;

import io.extendedweb.aloft.lib._AloftProject;
import io.extendedweb.aloft.lib.tests._TestProject;
import io.extendedweb.aloft.server.run.cli.Help;
import io.extendedweb.aloft.server.run.cli.commands.base.Command;
import io.extendedweb.aloft.server.run.cli.commands.base.HandlesCommands;
import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.server.base.http.WebServer;
import io.extendedweb.aloft.server.base.http.debug.DebugServer;
import io.extendedweb.aloft.server.base.threading.ThreadGroup;
import io.extendedweb.aloft.server.base.threading.types.DetachedThread;
import com.fortrow.jflux.todash.__;

import java.io.IOException;

public class Serve extends HandlesCommands {

    public Serve(Command command) {
        super(command);
    }

    @Override
    public void run() {
        int port = 8080;
        ThreadGroup threadGroup = new ThreadGroup(true);
        threadGroup.appendThread(getServerThread("", port));
        threadGroup.joinGroup(true);
    }

    @Override
    public Help help() {
        return null;
    }

    private DetachedThread getServerThread(String config, int port) {
        DetachedThread thr = new DetachedThread(5000) {
            @Override
            protected boolean execute() {
                return true;
            }
            @Override
            protected void onStart() {
                try {
                    setVar("server", new WebServer((int) getVar("port"), -1, !hasFlag("public"), _TestProject.launch(new String[]{"MY_PROJECT", "/"})));
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            @Override
            protected void onStop() {
                if(!issetVar("server")) return;
                ((WebServer) getVar("server")).stop();
                removeVar("server");
            }
        };
        thr.setVar("port", port);
        return thr;
    }

}
