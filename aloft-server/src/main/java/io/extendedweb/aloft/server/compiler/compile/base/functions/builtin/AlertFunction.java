package io.extendedweb.aloft.server.compiler.compile.base.functions.builtin;

import io.extendedweb.aloft.lib.html.elements.js.JavaScriptObject;
import io.extendedweb.aloft.server.compiler.compile.base.AloftBuiltInFunction;
import io.extendedweb.aloft.server.compiler.compile.base.AloftServerCode;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;

public class AlertFunction extends AloftBuiltInFunction {

    private String value;

    public AlertFunction(AloftParser.CallExprContext ctx) {
        super(ctx);
        this.value = args[0].get();
    }

    @Override
    protected boolean serverSide() {
        return false;
    }

    @Override
    protected boolean clientSide() {
        return true;
    }

    @Override
    public JavaScriptObject getObject() {
        return new JavaScriptObject() {
            @Override
            protected void create() {
                call("alert", FunctionArg.raw("\"" + value + "\""));
            }
        };
    }

    @Override
    public AloftServerCode server() {
        return null;
    }
}
