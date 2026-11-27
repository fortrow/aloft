package io.extendedweb.aloft.server.compiler.compile.base.functions.builtin;

import io.extendedweb.aloft.server.compiler.compile.base.AloftBuiltInFunction;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;

public class BuiltInFunctionParser {

    public static AloftBuiltInFunction check(String name, AloftParser.CallExprContext ctx) {
        if(name.equals("alert")) return new AlertFunction(ctx);
        return null;
    }

}
