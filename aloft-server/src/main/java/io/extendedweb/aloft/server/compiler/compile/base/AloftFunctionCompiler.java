package io.extendedweb.aloft.server.compiler.compile.base;

import org.antlr.v4.runtime.ParserRuleContext;
import io.extendedweb.aloft.server.compiler.compile.base.functions.base.AloftFunctionObject;
import io.extendedweb.aloft.server.compiler.compile.base.functions.builtin.BuiltInFunctionParser;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftAccess;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftObject;
import io.extendedweb.aloft.server.compiler.exceptions.CompilerException;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;
import com.fortrow.jflux.todash.__;

import java.util.ArrayList;
import java.util.List;

public class AloftFunctionCompiler {

    public static AloftFunctionContainer compile(AloftObject aloftObject, AloftParser.SlotContext ctx, CompiledObjectsRegister register) {
        AloftParser.Slot_declarationContext declarationCtx = ctx.slot_declaration();
        AloftFunctionType type = AloftFunctionType.UPDATE;
        String name = getFunctionName(declarationCtx.name_declaration());
        ArrayList<String> args = getArgs(declarationCtx.var_args());
        argCheck(args, register);
        if(aloftObject.functionExists(name, false, args)) return null;
        return new AloftFunctionContainer(type, false, true, null, AloftAccess.AloftAccessType.PRIVATE, name, args, ctx.function_curly_block(), register, aloftObject);
    }

    public static AloftFunctionContainer compile(AloftObject aloftObject, AloftParser.FunctionContext ctx, CompiledObjectsRegister register, boolean forUpdate) {
        AloftParser.Function_declarationContext declarationCtx = ctx.function_declaration();
        AloftFunctionType type = AloftFunctionTypeParser.parse(declarationCtx, register);
        String callableTarget = extractCallableTarget(declarationCtx);
        String name = getFunctionName(declarationCtx.name_declaration());
        AloftAccess access = getFunctionAccess(declarationCtx);
        ArrayList<String> args = getArgs(declarationCtx.var_args());
        argCheck(args, register);
        boolean arrayReturn = isArray(declarationCtx);
        if(aloftObject.functionExists(name, arrayReturn, args)) return null;
        return new AloftFunctionContainer(type, arrayReturn, false, callableTarget, access.getType(), name, args, ctx.function_curly_block(), register, aloftObject);
    }

    private static String extractCallableTarget(AloftParser.Function_declarationContext ctx) {
        if (!__.isset(ctx) || !__.isset(ctx.function_types())) return null;
        AloftParser.Callable_return_typeContext crt = ctx.function_types().callable_return_type();
        if (__.isset(crt) && __.isset(crt.var_name())) {
            return crt.var_name().getText();
        }
        return null;
    }

    public static AloftFunctionContainer compile(AloftObject aloftObject, AloftParser.UpdateContext ctx, CompiledObjectsRegister register) throws CompilerException {
        AloftParser.Update_declarationContext declarationCtx = ctx.update_declaration();
        AloftFunctionType type = AloftFunctionType.UPDATE;
        String name = getFunctionName(declarationCtx.name_declaration());
        ArrayList<String> args = getArgs(declarationCtx.var_args());
        argCheck(args, register);
        assertVoidUpdateBody(ctx.function_curly_block(), name, aloftObject);
        if(aloftObject.functionExists(name, false, args)) return null;
        boolean isStatic = __.isset(declarationCtx.STATIC_UPDATE_KEYWORD()) || __.isset(declarationCtx.STATIC_ACCESS());
        boolean isPrivate = __.isset(declarationCtx.name_declaration().private_named());
        AloftAccess.AloftAccessType access = isStatic
                ? (isPrivate ? AloftAccess.AloftAccessType.PRIVATE_STATIC : AloftAccess.AloftAccessType.PUBLIC_STATIC)
                : AloftAccess.AloftAccessType.PRIVATE;
        return new AloftFunctionContainer(type, false, access, name, args, ctx.function_curly_block(), register, aloftObject);
    }

    private static void assertVoidUpdateBody(org.antlr.v4.runtime.tree.ParseTree node, String fnName, AloftObject owner) throws CompilerException {
        if (node == null) return;
        if (node instanceof AloftParser.Return_statementContext ret) {
            if (__.isset(ret.expression()) || __.isset(ret.object_literal()) || __.isset(ret.array())
                    || __.isset(ret.component_tree()) || __.isset(ret.query())) {
                new io.extendedweb.aloft.server.compiler.compile.supporting.ContextContainer(ret, owner != null ? owner.getFile() : null).e(
                        "Update function '" + fnName + "' is void and cannot return a value; mutate component properties or elements instead.",
                        CompilerException.ExceptionType.CRITICAL);
            }
            return;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            assertVoidUpdateBody(node.getChild(i), fnName, owner);
        }
    }

    public static String getFunctionName(AloftParser.Function_declarationContext ctx, CompiledObjectsRegister register, AloftObject aloftObject) {
        return getFunctionName(ctx.name_declaration());
    }

    private static String getFunctionName(AloftParser.Name_declarationContext nameCtx) {
        if(__.isset(nameCtx.private_named())) return nameCtx.private_named().var_name().getText();
        return nameCtx.var_name().getText();
    }

    private static AloftAccess getFunctionAccess(AloftParser.Function_declarationContext ctx) {
        boolean isStatic = __.isset(ctx.STATIC_ACCESS());
        AloftParser.Name_declarationContext nameCtx = ctx.name_declaration();
        boolean isPrivate = __.isset(nameCtx.private_named());
        return AloftAccess.getFunctionType(isStatic, isPrivate);
    }

    private static boolean isArray(AloftParser.Function_declarationContext ctx) {
        return __.isset(ctx.function_types())
                && __.isset(ctx.function_types().var_type())
                && __.isset(ctx.function_types().var_type().ARRAY_TYPE_SUFFIX());
    }

    private static ArrayList<String> getArgs(AloftParser.Var_argsContext argsCtx) {
        ArrayList<String> args = new ArrayList<>();
        if(!__.isset(argsCtx) || !__.isset(argsCtx.param_decl_items())) return args;
        AloftParser.Param_decl_itemsContext items = argsCtx.param_decl_items();
        for(AloftParser.Param_declContext param : items.param_decl()) {
            args.add(__.isset(param.var_name()) ? param.var_name().getText() : param.html_element().getText());
        }
        if(__.isset(items.rest_param())) {
            args.add(null);
            args.add(items.rest_param().var_name().getText());
        }
        return args;
    }

    private static ArrayList<String> argCheck(ArrayList<String> args, CompiledObjectsRegister register) {
        return new ArrayList<>();
    }

    public static ArrayList<AloftFunctionObject> compileChild(AloftParser.Function_curly_blockContext ctx, CompiledObjectsRegister global, AloftObject aloftObject, boolean update) {
        TempFunctionRegister register = new TempFunctionRegister(global, aloftObject, update);
        ArrayList<AloftFunctionObject> functionObjects = new ArrayList<>();
        List<AloftParser.Function_syntaxContext> root = ctx.function_syntax();
        for(AloftParser.Function_syntaxContext stmt : root) {
            if(__.isset(stmt.expression_statement()) && stmt.expression_statement().expression() instanceof AloftParser.CallExprContext callCtx) {
                functionObjects.addAll(compileStatement(callCtx, register));
            } else if(__.isset(stmt.declare_variable())) {
                AloftFunctionObject obj = compileStatement(stmt.declare_variable(), register);
                if(obj != null) functionObjects.add(obj);
            } else if(__.isset(stmt.assign_variable())) {
                AloftFunctionObject obj = compileStatement(stmt.assign_variable(), register);
                if(obj != null) functionObjects.add(obj);
            } else if(__.isset(stmt.return_statement())) {
                AloftFunctionObject obj = compileStatement(stmt.return_statement(), register);
                if(obj != null) functionObjects.add(obj);
            }
        }
        return functionObjects;
    }

    private static ArrayList<AloftFunctionObject> compileStatement(AloftParser.CallExprContext ctx, TempFunctionRegister register) {
        try {
            return register.createIf(ctx);
        } catch (CompilerException e) {
            throw new RuntimeException(e);
        }
    }

    private static AloftFunctionObject compileStatement(AloftParser.Declare_variableContext ctx, TempFunctionRegister register) {
        return register.createIf(ctx);
    }

    private static AloftFunctionObject compileStatement(AloftParser.Assign_variableContext ctx, TempFunctionRegister register) {
        return register.createIf(ctx);
    }

    private static AloftFunctionObject compileStatement(AloftParser.Return_statementContext ctx, TempFunctionRegister register) {
        return register.createIf(ctx);
    }

    public static class TempFunctionRegister {

        CompiledObjectsRegister global;
        AloftObject aloftObject;
        boolean update;

        TempFunctionRegister(CompiledObjectsRegister global, AloftObject aloftObject, boolean update) {
            this.global = global;
            this.aloftObject = aloftObject;
            this.update = update;
        }

        public ArrayList<AloftFunctionObject> createIf(AloftParser.CallExprContext ctx) throws CompilerException {
            ArrayList<AloftFunctionObject> list = new ArrayList<>();
            String target = ctx.expression().getText();
            if(__.includes(target, "this.")) {
                String functionName = target.replace("this.", "");
                AloftBuiltInFunction builtin = BuiltInFunctionParser.check(functionName, ctx);
                if(!__.isset(builtin)) {
                    AloftFunctionContainer resolved = aloftObject.getFunctionByName(functionName, global);
                    if(resolved != null && resolved.objects() != null) list.addAll(resolved.objects());
                } else {
                    list.add(builtin);
                }
            }
            return list;
        }

        public AloftFunctionObject createIf(AloftParser.Declare_variableContext ctx) {
            return null;
        }

        public AloftFunctionObject createIf(AloftParser.Assign_variableContext ctx) {
            return null;
        }

        public AloftFunctionObject createIf(AloftParser.Return_statementContext ctx) {
            return null;
        }

    }

}
