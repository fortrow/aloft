package io.extendedweb.aloft.server.compiler.compile.base.builtin;

import io.extendedweb.aloft.lib.lang.structure.elements.types.CenteredAloftElement;
import io.extendedweb.aloft.lib.lang.structure.elements.types.TextAloftElement;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftBuiltInComponentClass;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftComponentClass;

import java.util.ArrayList;
import java.util.HashMap;

public class RegisterElementClasses {

    public static void register(HashMap<String, AloftComponentClass> list, CompiledObjectsRegister register) {
//        put("Button", new AloftBuiltInComponentClass(ButtonAloftElement.class), list, register, "__buton_default__");
        put("Text", new AloftBuiltInComponentClass(TextAloftElement.class), list, register);
//        put("Column", new AloftBuiltInComponentClass(ColumnAloftElement.class), list, register);
        put("Centered", new AloftBuiltInComponentClass(CenteredAloftElement.class), list, register);
    }

    private static void put(String name, AloftBuiltInComponentClass c, HashMap<String, AloftComponentClass> list, CompiledObjectsRegister register, String subtype) {
        list.put(name, c);
    }

    private static void put(String name, AloftBuiltInComponentClass c, HashMap<String, AloftComponentClass> list, CompiledObjectsRegister register) {
        list.put(name, c);
    }

}
