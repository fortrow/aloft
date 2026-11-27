package io.extendedweb.aloft.server.compiler.compile.base;

import org.antlr.v4.runtime.ParserRuleContext;
import io.extendedweb.aloft.lib.lang.types.base.T;
import io.extendedweb.aloft.lib.lang.types.base.V;
import io.extendedweb.aloft.lib.lang.types.t.*;
import io.extendedweb.aloft.lib.lang.types.v.NullV;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftVariable;
import io.extendedweb.aloft.server.compiler.compile.supporting.BuiltComponentContainerT;
import io.extendedweb.aloft.server.compiler.compile.supporting.ContextContainer;
import io.extendedweb.aloft.server.compiler.exceptions.CompilerException;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;
import com.fortrow.jflux.todash.__;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

public class TypeCompiler {

    public static V compile(ContextContainer ctx) {
        ParserRuleContext o = ctx.context();
        if(o instanceof AloftParser.Property_valueContext) return property(ctx);
        return null;
    }

    public static V compile(T type, ContextContainer ctx, CompiledObjectsRegister register, AtomicReference<ArrayList<AloftVariable>> instanceVars) throws CompilerException {
        ParserRuleContext o = ctx.context();
        if(o instanceof AloftParser.Property_valueContext)
            if(type instanceof DynamicT) return property(ctx);
            else return property(type, ctx, register, instanceVars);
        return null;
    }

    private static V property(ContextContainer val) {
        return new DynamicT().value(getValue(val));
    }

    private static V property(T type, ContextContainer val, CompiledObjectsRegister register, AtomicReference<ArrayList<AloftVariable>> instanceVars) throws CompilerException {
        AloftParser.Property_valueContext ctx = (AloftParser.Property_valueContext) val.context();

        String varRef = extractVariableRef(ctx);
        if(varRef != null && instanceVars != null && instanceVars.get() != null) {
            for (AloftVariable var : instanceVars.get()) {
                String identifier = var.getIdentifier();
                String candidate = var.isScoped() ? varRef.replace("this.", "") : varRef;
                if (__.same(identifier, candidate)) {
                    if (type.getClass().getName().equals(var.getType().getClass().getName())) {
                        return var.value();
                    }
                }
            }
        }
        if(type instanceof StringT) {
            if(!assertString(ctx)) val.e("Property value got unexpected data type, expected string.", CompilerException.ExceptionType.CRITICAL);
            String str = string(ctx);
            return type.value(str);
        }
        if(type instanceof PathT) {
            if(!assertPath(ctx)) val.e("Property value got unexpected data type, expected path.", CompilerException.ExceptionType.CRITICAL);
            String path = path(ctx);
            return type.value(path);
        }
        if(type instanceof NumberT) {
            if(!assertNumber(ctx)) val.e("Property value got unexpected data type, expected number.", CompilerException.ExceptionType.CRITICAL);
            String num = number(ctx);
            return type.value(num);
        }
        if(type instanceof BooleanT) {
            if(!assertBoolean(ctx)) val.e("Property value got unexpected data type, expected boolean.", CompilerException.ExceptionType.CRITICAL);
            Boolean boolVal = bool(ctx);
            return type.value(boolVal);
        }
        if(type instanceof ArrayT) {
            if(!assertArray(ctx)) val.e("Property value got unexpected data type, expected array.", CompilerException.ExceptionType.CRITICAL);
            Object[] arr = array(ctx);
            return type.value(arr);
        }
        if(type instanceof BuiltComponentContainerT) {
            if(!assertComponent(ctx)) val.e("Property value got unexpected data type, expected component.", CompilerException.ExceptionType.CRITICAL);
            return ((BuiltComponentContainerT) type).value(new ContextContainer(ctx.component_tree(), val.getFile()), register, instanceVars);
        }

        return new NullV();
    }

    private static AloftParser.PrimaryContext unwrapPrimary(AloftParser.Property_valueContext ctx) {
        if(__.isset(ctx.expression()) && ctx.expression() instanceof AloftParser.PrimaryExprContext p) {
            return p.primary();
        }
        return null;
    }

    private static String extractVariableRef(AloftParser.Property_valueContext ctx) {
        if(!__.isset(ctx.expression())) return null;
        if(ctx.expression() instanceof AloftParser.PrimaryExprContext p && __.isset(p.primary().var_name())) {
            return p.primary().var_name().getText();
        }
        if(ctx.expression() instanceof AloftParser.MemberExprContext) {
            return ctx.expression().getText();
        }
        return null;
    }

    private static boolean assertComponent(AloftParser.Property_valueContext ctx) {
        return __.isset(ctx.component_tree());
    }

    private static boolean assertString(AloftParser.Property_valueContext ctx) {
        AloftParser.PrimaryContext primary = unwrapPrimary(ctx);
        return primary != null && __.isset(primary.literal()) && __.isset(primary.literal().string());
    }

    private static boolean assertPath(AloftParser.Property_valueContext ctx) {
        return __.isset(ctx.path());
    }

    private static boolean assertArray(AloftParser.Property_valueContext ctx) {
        return __.isset(ctx.array());
    }

    private static boolean assertNumber(AloftParser.Property_valueContext ctx) {
        AloftParser.PrimaryContext primary = unwrapPrimary(ctx);
        return primary != null && __.isset(primary.literal()) && __.isset(primary.literal().number());
    }

    private static boolean assertBoolean(AloftParser.Property_valueContext ctx) {
        AloftParser.PrimaryContext primary = unwrapPrimary(ctx);
        return primary != null && __.isset(primary.literal()) && __.isset(primary.literal().bool_literal());
    }

    private static Boolean bool(ParserRuleContext ctx) {
        if (ctx instanceof AloftParser.Property_valueContext p) return bool(p);
        return null;
    }

    private static Boolean bool(AloftParser.Property_valueContext ctx) {
        if (!assertBoolean(ctx)) return null;
        return Boolean.parseBoolean(unwrapPrimary(ctx).literal().bool_literal().getText());
    }

    private static String string(ParserRuleContext ctx) {
        if(ctx instanceof AloftParser.Property_valueContext p) return string(p);
        return null;
    }

    private static String string(AloftParser.Property_valueContext ctx) {
        if(!assertString(ctx)) return null;
        return unwrapPrimary(ctx).literal().string().getText();
    }

    private static String number(ParserRuleContext ctx) {
        if(ctx instanceof AloftParser.Property_valueContext p) return number(p);
        return null;
    }

    private static String number(AloftParser.Property_valueContext ctx) {
        if(!assertNumber(ctx)) return null;
        return unwrapPrimary(ctx).literal().number().getText();
    }

    private static String path(ParserRuleContext ctx) {
        if(ctx instanceof AloftParser.Property_valueContext p) return path(p);
        return null;
    }

    private static String path(AloftParser.Property_valueContext ctx) {
        if(!assertPath(ctx)) return null;
        return ctx.path().getText();
    }

    private static V[] array(ParserRuleContext ctx) {
        if(ctx instanceof AloftParser.Property_valueContext p) return array(p);
        return null;
    }

    private static V[] array(AloftParser.Property_valueContext ctx) {
        if(!assertArray(ctx)) return null;
        AloftParser.ArrayContext arrCtx = ctx.array();
        List<AloftParser.Property_valueContext> values = arrCtx.property_value();
        V[] arr = new V[values.size()];
        for(int i = 0; i < values.size(); i++) {
            arr[i] = getValue(values.get(i));
        }
        return arr;
    }

    private static V getValue(ContextContainer ctx) {
        return getValue(ctx.context());
    }

    private static V getValue(ParserRuleContext val) {
        if(__.isset(string(val))) return new StringT().value(string(val));
        if(__.isset(bool(val))) return new BooleanT().value(bool(val));
        if(__.isset(number(val))) return new NumberT().value(number(val));
        if(__.isset(path(val))) return new PathT().value(path(val));
        if(__.isset(array(val))) return new ArrayT().value(array(val));
        return new NullV();
    }

}
