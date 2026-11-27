package io.extendedweb.aloft.server.compiler.compile.base;

import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;
import com.fortrow.jflux.todash.__;

public class AloftFunctionTypeParser {

    public static AloftFunctionType parse(AloftParser.Function_declarationContext ctx, CompiledObjectsRegister register) {
        AloftParser.Function_typesContext typesCtx = ctx.function_types();
        if(!__.isset(typesCtx)) return AloftFunctionType.VOID;
        if(__.isset(typesCtx.callable_return_type())) return AloftFunctionType.CALLABLE;
        String typeStr = typesCtx.getText();
        if(__.same("update", typeStr)) return AloftFunctionType.UPDATE;
        if(__.same("void", typeStr)) return AloftFunctionType.VOID;
        AloftParser.Var_typeContext varTypeCtx = typesCtx.var_type();
        if(__.isset(varTypeCtx)) return getBuiltInType(varTypeCtx, register);
        return null;
    }

    private static AloftFunctionType getBuiltInType(AloftParser.Var_typeContext ctx, CompiledObjectsRegister register) {
        if (__.isset(ctx.var_type_base().var_name())) return getObjectType(ctx.var_type_base().var_name(), register);
        String type = ctx.var_type_base().getText();
        return switch (type) {
            case "string" -> AloftFunctionType.STRING;
            case "int", "integer", "decimal", "float", "number" -> AloftFunctionType.NUMBER;
            case "bool", "boolean" -> AloftFunctionType.BOOLEAN;
            case "time" -> AloftFunctionType.TIME;
            default -> AloftFunctionType.COMPONENT;
        };
    }

    private static AloftFunctionType getObjectType(AloftParser.Var_nameContext ctx, CompiledObjectsRegister register) {
        return AloftFunctionType.COMPONENT;
    }

}
