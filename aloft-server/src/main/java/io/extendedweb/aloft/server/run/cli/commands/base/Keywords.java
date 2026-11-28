package io.extendedweb.aloft.server.run.cli.commands.base;

import io.extendedweb.aloft.server.run.cli.commands.keywords.Add;
import io.extendedweb.aloft.server.run.cli.commands.keywords.Build;
import io.extendedweb.aloft.server.run.cli.commands.keywords.Dev;
import io.extendedweb.aloft.server.run.cli.commands.keywords.Extension;
import io.extendedweb.aloft.server.run.cli.commands.keywords.Install;
import io.extendedweb.aloft.server.run.cli.commands.keywords.Migrate;
import io.extendedweb.aloft.server.run.cli.commands.keywords.Module;
import io.extendedweb.aloft.server.run.cli.commands.keywords.New;
import io.extendedweb.aloft.server.run.cli.commands.keywords.Remove;
import io.extendedweb.aloft.server.run.cli.commands.keywords.Serve;
import io.extendedweb.aloft.server.run.cli.commands.keywords.Debug;

import java.util.Arrays;
import java.util.HashMap;

@SuppressWarnings("ALL")
public class Keywords {

    private static final Class[] commands = new Class[]{
        Serve.class,
        Build.class,
        Debug.class,
        Dev.class,
        New.class,
        Migrate.class,
        Module.class,
        Add.class,
        Install.class,
        Remove.class,
        Extension.class
    };

    private static final Class[] required = new Class[]{
    };

    private static final HashMap<String, Object[]> flags = new HashMap<String, Object[]>() {{
            put("--localhost", new Object[]{ new Arg("--localhost"), Serve.class });
            put("--ipv6", new Object[]{ new Arg("--ipv6"), Serve.class });
            put("--balanced", new Object[]{ (new Arg("--balanced")), Serve.class });
            put("--public", new Object[]{ (new Arg("--public")), new Class[]{ Debug.class, Dev.class } });
            put("--secure", new Object[]{ (new Arg("--secure")), new Class[]{ Debug.class, Dev.class } });
            put("--port", new Object[]{ (new Arg("--port", true)), new Class[]{ Debug.class, Dev.class } });
            put("--src", new Object[]{ (new Arg("--src", true)), new Class[]{ Debug.class, Dev.class, Migrate.class, Build.class } });
            put("--config", new Object[]{ (new Arg("--config", true)), new Class[]{ Debug.class, Dev.class, Migrate.class, Build.class } });
            put("--steps", new Object[]{ (new Arg("--steps", true)), Migrate.class });
            put("--targets", new Object[]{ (new Arg("--targets", true)), Build.class });
            put("--out", new Object[]{ (new Arg("--out", true)), new Class[]{ Build.class, New.class, Module.class } });
            put("--name", new Object[]{ (new Arg("--name", true)), new Class[]{ New.class, Module.class, Add.class, Remove.class } });
            put("--type", new Object[]{ (new Arg("--type", true)), Module.class });
            put("--path", new Object[]{ (new Arg("--path", true)), Add.class });
            put("--package", new Object[]{ (new Arg("--package")), Build.class });
    }};

    public static Class getClass(String cmd) {
        try {
            return Class.forName("io.extendedweb.aloft.server.run.cli.commands.keywords." + cmd.substring(0, 1).toUpperCase() + cmd.substring(1));
        } catch (Exception ignored) {}
        return null;
    }

    public static boolean exists(String cmd) {
        try {
            return Arrays.asList(commands).contains(getClass(cmd));
        } catch (Exception e) {e.printStackTrace();}
        return false;
    }

    public static boolean requiresValue(String cmd) {
        try {
            return Arrays.asList(required).contains(getClass(cmd));
        } catch (Exception ignored) {}
        return false;
    }

    public static boolean flagExists(String className, String flag) {
        try {
            Class<?> c = getClass(className);
            if(flags.containsKey(flag.toLowerCase())) {
                Object[] v = flags.get(flag.toLowerCase());
                if(v[1] instanceof Class<?>[] arr) {
                    for (Class<?> _c : arr) {
                        if(_c == c) return true;
                    }
                } else {
                    if(((Class<?>) v[1]) == c) return true;
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    public static Arg getFlagArg(String flag) {
        try {
            if (flag == null) return null;
            String key = flag.toLowerCase();
            if (!key.startsWith("--")) key = "--" + key;
            if (flags.containsKey(key)) {
                Object[] v = flags.get(key);
                return (Arg) v[0];
            }
        } catch (Exception ignored) {}
        return null;
    }

}
