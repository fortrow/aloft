package io.extendedweb.aloft.server.compiler.compile.base.functions.builtin;

import io.extendedweb.aloft.server.compiler.compile.base.AloftBuiltInFunction;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;

public class GoToFunction extends AloftBuiltInFunction {

    public GoToFunction(AloftParser.CallExprContext ctx) {
        super(ctx);
    }

    @Override
    protected boolean serverSide() {
        return false;
    }

    @Override
    protected boolean clientSide() {
        return false;
    }
}
