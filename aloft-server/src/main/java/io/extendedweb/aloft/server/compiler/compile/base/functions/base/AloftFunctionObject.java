package io.extendedweb.aloft.server.compiler.compile.base.functions.base;

import io.extendedweb.aloft.lib.html.elements.js.JavaScriptObject;
import io.extendedweb.aloft.lib.lang.base.BuildsJavascript;
import io.extendedweb.aloft.lib.lang.types.base.T;
import io.extendedweb.aloft.lib.lang.types.base.V;
import io.extendedweb.aloft.server.compiler.compile.base.AloftFunctionCompiler;
import io.extendedweb.aloft.server.compiler.compile.base.AloftServerCode;
import io.extendedweb.aloft.server.compiler.compile.supporting.BuildsJava;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;
import com.fortrow.jflux.todash.__;

import java.util.List;

public abstract class AloftFunctionObject implements BuildsJava, BuildsJavascript {

    private Type type;
    protected V[] args;

    protected abstract boolean serverSide();
    protected abstract boolean clientSide();

    public AloftFunctionObject(Type type, V...args) {
        this.type = type;
        this.args = args;
    }

    protected static V[] parseArgsFromCall(AloftParser.Arg_listContext ctx) {
        if(!__.isset(ctx)) return new V[0];
        List<AloftParser.Arg_itemContext> paramsList = ctx.arg_item();
        V[] values = new V[paramsList.size()];
        for(int i = 0; i < paramsList.size(); i++) {
            AloftParser.Arg_itemContext param = paramsList.get(i);
            if(__.isset(param.expression()) && param.expression() instanceof AloftParser.PrimaryExprContext primaryExpr
                    && __.isset(primaryExpr.primary().literal())
                    && __.isset(primaryExpr.primary().literal().string())) {
                String raw = primaryExpr.primary().literal().string().getText();
                String str = raw.length() >= 2 ? raw.substring(1, raw.length() - 1) : raw;
                values[i] = T.string().value(str);
            }
        }
        return values;
    }

    @Override
    public AloftServerCode server() {
        return null;
    }

    @Override
    public JavaScriptObject getObject() {
        return null;
    }

    public enum Type {
        FUNCTION_CALL,
        DECLARE_VARIABLE,
        ASSIGN_VARIABLE,
        CONSTRUCTOR,
    }

}
