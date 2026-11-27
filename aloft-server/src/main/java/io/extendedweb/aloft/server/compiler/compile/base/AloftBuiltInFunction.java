package io.extendedweb.aloft.server.compiler.compile.base;

import io.extendedweb.aloft.lib.html.elements.js.JavaScriptObject;
import io.extendedweb.aloft.lib.lang.base.BuildsJavascript;
import io.extendedweb.aloft.lib.lang.types.base.V;
import io.extendedweb.aloft.server.compiler.compile.base.functions.base.AloftFunctionObject;
import io.extendedweb.aloft.server.compiler.compile.supporting.BuildsJava;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;

public abstract class AloftBuiltInFunction extends AloftFunctionObject {

    protected JavaScriptObject js;
    protected AloftServerCode server;

    public AloftBuiltInFunction(AloftParser.CallExprContext ctx) {
        super(Type.FUNCTION_CALL, parseArgsFromCall(ctx.arg_list()));
    }
}
