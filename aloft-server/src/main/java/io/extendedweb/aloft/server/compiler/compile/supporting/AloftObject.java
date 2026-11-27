package io.extendedweb.aloft.server.compiler.compile.supporting;

import org.antlr.v4.runtime.ParserRuleContext;
import io.extendedweb.aloft.lib.lang.structure.components.AloftComponent;
import io.extendedweb.aloft.lib.lang.types.base.V;
import io.extendedweb.aloft.lib.lang.types.t.AloftComponentT;
import io.extendedweb.aloft.lib.lang.types.t.PathT;
import io.extendedweb.aloft.server.compiler.compile.base.AloftFunction;
import io.extendedweb.aloft.server.compiler.compile.base.AloftFunctionCompiler;
import io.extendedweb.aloft.server.compiler.compile.base.AloftFunctionContainer;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.compiler.compile.base.register.ComponentObjectRegister;
import io.extendedweb.aloft.server.compiler.exceptions.CompilerException;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;
import com.fortrow.jflux.todash.__;

import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

public abstract class AloftObject implements CompilesAloftObjects {

    private String named = null;
    private ArrayList<AloftObjectProperty> defaultProperties = new ArrayList<>();
    protected ArrayList<AloftObjectProperty> properties = new ArrayList<>();
    protected AtomicReference<ArrayList<AloftVariable>> variables = new AtomicReference<ArrayList<AloftVariable>>();
    protected ArrayList<AloftFunctionContainer> functions = new ArrayList<>();
    protected ArrayList<io.extendedweb.aloft.server.compiler.compile.base.objects.QueryAloftObject> queries = new ArrayList<>();
    private Class<?> type = null;
    private List<AloftParser.SyntaxContext> syntax;
    protected File file = null;
    protected ParserRuleContext ctx;
    protected CompiledObjectsRegister register;

    public AloftObject() { }

    public ParserRuleContext getContext() {
        return this.ctx;
    }

    public AloftObject(ParserRuleContext ctx, CompiledObjectsRegister register, File file) throws CompilerException {
        this.file = file;
        this.ctx = ctx;
        this.register = register;
        properties(defaultProperties);
        List<AloftParser.SyntaxContext> syntax = preCompile(ctx);
        this.syntax = syntax;
        compile(syntax, register);
    }

    protected void registerComponent(AloftComponent component) {
        this.register.getComponentsRegister().register(component.getName(), new AloftComponentClass(component, this.register, this.variables));
    }

    @Override
    public List<AloftParser.SyntaxContext> preCompile(ParserRuleContext ctx) {
        try {
            Method method = ctx.getClass().getMethod(namedVar());
            Object invoked = method.invoke(ctx);
            ParserRuleContext result;
            if (invoked instanceof List<?> list && !list.isEmpty()) {
                result = (ParserRuleContext) list.get(0);
            } else {
                result = (ParserRuleContext) invoked;
            }
            if (result != null) {
                named(result.getText());
            }
            return getSyntaxFromContext(ctx);
        } catch (Exception e) { e.printStackTrace(); }
        return null;
    }

    private List<AloftParser.SyntaxContext> getSyntaxFromContext(ParserRuleContext ctx) {
        try {
            AloftParser.Curly_blockContext innerCtx = (AloftParser.Curly_blockContext) ctx.getClass().getMethod("curly_block").invoke(ctx);
            return innerCtx.syntax();
        } catch (NoSuchMethodException e) {
            throw new RuntimeException(e);
        } catch (InvocationTargetException e) {
            throw new RuntimeException(e);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    protected CompiledAloftObject getCompiled() {
        return null;
    }

    @Override
    public void parseVariables(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) {
        for(AloftParser.SyntaxContext ctx : syntax) {
            AloftParser.Declare_variableContext declareCtx = ctx.declare_variable();
            if(!__.isset(declareCtx)) continue;
            ArrayList<AloftVariable> vars = AloftVariable.fromContext(declareCtx, getName());
            ArrayList<AloftVariable> __v = variables.get() == null ? new ArrayList<>() : variables.get();
            __v.addAll(vars);
            variables.set(__v);
        }
    }

    @Override
    public void parseProperties(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) throws CompilerException {
        for(AloftParser.SyntaxContext ctx : syntax) {
            AloftParser.PropertyContext pCtx = ctx.property();
            if(!__.isset(pCtx)) continue;
            AloftParser.Property_nameContext varCtx = pCtx.property_name();
            String var_name = varCtx.getText();
            AloftObjectProperty property = findProperty(var_name);
            properties.add(property.cloneProperty(property.getType(), new ContextContainer(pCtx.property_value(), file), variables));
        }
    }

    protected AloftObjectProperty getProperty(String key) {
        for(AloftObjectProperty prop : properties) {
            if(__.same(prop.getName(), key)) return prop;
        }
        return null;
    }

    protected V getPropertyValue(String key) {
        for(AloftObjectProperty prop : properties) {
            if(__.same(prop.getName(), key)) return prop.getValue();
        }
        return V.nothing();
    }

    @Override
    public void parseFunctions(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) throws CompilerException {
        for(AloftParser.SyntaxContext ctx : syntax) {
            AloftParser.SlotContext fCtx = ctx.slot();
            if(!__.isset(fCtx)) continue;
            AloftFunctionContainer func = AloftFunctionCompiler.compile(this, fCtx, register);
            if(__.isset(func)) functions.add(func);
            else new ContextContainer(fCtx, file).e("Duplicate function name.", CompilerException.ExceptionType.FATAL);
        }
        for(AloftParser.SyntaxContext ctx : syntax) {
            AloftParser.UpdateContext fCtx = ctx.update();
            if(!__.isset(fCtx)) continue;
            AloftFunctionContainer func = AloftFunctionCompiler.compile(this, fCtx, register);
            if(__.isset(func)) functions.add(func);
            else new ContextContainer(fCtx, file).e("Duplicate function name.", CompilerException.ExceptionType.FATAL);
        }
        for(AloftParser.SyntaxContext ctx : syntax) {
            AloftParser.FunctionContext fCtx = ctx.function();
            if(!__.isset(fCtx)) continue;
            AloftFunctionContainer func = AloftFunctionCompiler.compile(this, fCtx, register, false);
            if(__.isset(func)) functions.add(func);
            else new ContextContainer(fCtx, file).e("Duplicate function name.", CompilerException.ExceptionType.FATAL);
        }
    }

    public AloftFunctionContainer getFunctionByName(String name, CompiledObjectsRegister register) throws CompilerException {
        //todo check for array typed functions
        for(AloftParser.SyntaxContext ctx : syntax) {
            AloftParser.FunctionContext fCtx = ctx.function();
            if(!__.isset(fCtx)) continue;
            String curName = AloftFunctionCompiler.getFunctionName(fCtx.function_declaration(), register, this);
            if(!__.same(curName, name)) continue;
            return AloftFunctionCompiler.compile(this, fCtx, register, true);
        }
        return null;
    }

    public void parseQueries(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) throws CompilerException {
        if (this.queries == null) this.queries = new ArrayList<>();
        for (AloftParser.SyntaxContext stmt : syntax) {
            if (__.isset(stmt.query())) {
                this.queries.add(io.extendedweb.aloft.server.compiler.compile.base.objects.QueryAloftObject.fromNestedContext(
                        stmt.query(), register, file, getName()));
            } else if (__.isset(stmt.declare_variable()) && __.isset(stmt.declare_variable().query())) {
                String assigned = null;
                AloftParser.VariableContext v = stmt.declare_variable().variable();
                if (__.isset(v)) {
                    AloftParser.Var_namesContext names = __.isset(v.private_named_multiple())
                            ? v.private_named_multiple().var_names() : v.var_names();
                    if (__.isset(names) && !names.var_name().isEmpty()) {
                        assigned = names.var_name(0).getText();
                    }
                }
                this.queries.add(io.extendedweb.aloft.server.compiler.compile.base.objects.QueryAloftObject.fromInlineContext(
                        stmt.declare_variable().query(), register, file, assigned, getName()));
            } else if (__.isset(stmt.function()) && __.isset(stmt.function().function_curly_block())) {
                extractFunctionBodyQueries(stmt.function().function_curly_block().function_syntax(), register);
            } else if (__.isset(stmt.slot()) && __.isset(stmt.slot().function_curly_block())) {
                extractFunctionBodyQueries(stmt.slot().function_curly_block().function_syntax(), register);
            } else if (__.isset(stmt.update()) && __.isset(stmt.update().function_curly_block())) {
                extractFunctionBodyQueries(stmt.update().function_curly_block().function_syntax(), register);
            }
        }
    }

    private void extractFunctionBodyQueries(List<AloftParser.Function_syntaxContext> body, CompiledObjectsRegister register) throws CompilerException {
        if (body == null) return;
        for (AloftParser.Function_syntaxContext fs : body) {
            if (__.isset(fs.query())) {
                this.queries.add(io.extendedweb.aloft.server.compiler.compile.base.objects.QueryAloftObject.fromInlineContext(
                        fs.query(), register, file, null, getName()));
            } else if (__.isset(fs.declare_variable()) && __.isset(fs.declare_variable().query())) {
                String assigned = null;
                AloftParser.VariableContext v = fs.declare_variable().variable();
                if (__.isset(v)) {
                    AloftParser.Var_namesContext names = __.isset(v.private_named_multiple())
                            ? v.private_named_multiple().var_names() : v.var_names();
                    if (__.isset(names) && !names.var_name().isEmpty()) {
                        assigned = names.var_name(0).getText();
                    }
                }
                this.queries.add(io.extendedweb.aloft.server.compiler.compile.base.objects.QueryAloftObject.fromInlineContext(
                        fs.declare_variable().query(), register, file, assigned, getName()));
            } else if (__.isset(fs.assign_variable()) && __.isset(fs.assign_variable().query())) {
                String assigned = fs.assign_variable().assignable().getText();
                this.queries.add(io.extendedweb.aloft.server.compiler.compile.base.objects.QueryAloftObject.fromInlineContext(
                        fs.assign_variable().query(), register, file, assigned, getName()));
            } else if (__.isset(fs.return_statement()) && __.isset(fs.return_statement().query())) {
                this.queries.add(io.extendedweb.aloft.server.compiler.compile.base.objects.QueryAloftObject.fromInlineContext(
                        fs.return_statement().query(), register, file, null, getName()));
            }
        }
    }

    public List<io.extendedweb.aloft.server.compiler.compile.base.objects.QueryAloftObject> getQueries() {
        return queries == null ? java.util.Collections.emptyList() : java.util.Collections.unmodifiableList(queries);
    }

    public io.extendedweb.aloft.server.compiler.compile.base.objects.QueryAloftObject getQuery(String name) {
        if (name == null || queries == null) return null;
        for (io.extendedweb.aloft.server.compiler.compile.base.objects.QueryAloftObject q : queries) {
            if (name.equals(q.getQueryName()) || name.equals(q.getAssignedVariableName())) {
                return q;
            }
        }
        return null;
    }

    public io.extendedweb.aloft.lib.lang.structure.AloftQuery buildQuerySet(CompiledObjectsRegister reg, com.fortrow.jflux.db.Db db) {
        io.extendedweb.aloft.lib.lang.structure.AloftQuery set = new io.extendedweb.aloft.lib.lang.structure.AloftQuery(getName(), db);
        if (queries != null) {
            for (io.extendedweb.aloft.server.compiler.compile.base.objects.QueryAloftObject q : queries) {
                String qName = q.getQueryName();
                if (qName != null && !qName.isBlank()) {
                    set.register(qName, q.buildQuery(reg, db));
                }
            }
        }
        return set;
    }

    @Override
    public ArrayList<AloftFunction> getFunctions() {
        ArrayList<AloftFunction> list = new ArrayList<>();
        for(AloftFunctionContainer container : functions) {
            list.add(new AloftFunction(container));
        }
        return list;
    }

    public boolean functionExists(String functionName, boolean isArray, ArrayList<String> args) {
        for(AloftFunctionContainer func : functions) {
            boolean exists = true;
            if(!__.same(func.getName(), functionName)) continue;
            if(func.isArray() != isArray) exists = false;
            if(func.getArgs().size() != args.size()) exists = false;
            return exists;
        }
        return false;
    }

    protected void registration(CompiledObjectsRegister register) {

    }

    @Override
    public String className() {
        return "_" + named + extendsClassName();
    }

    protected AloftObjectProperty findProperty(String name) {
        for(AloftObjectProperty prop : defaultProperties) {
            System.out.println("propName=" + prop.getName());
            if(__.same(prop.getName(), name)) return prop;
        }
        return null;
    }

    @Override
    public void named(String named) {
        this.named = named;
    }

    @Override
    public void type(Class<?> c) {
        this.type = c;
    }

    public String getName() {
        return named;
    }

    public ParserRuleContext getParserContext() {
        return ctx;
    }

    public File getFile() {
        return file;
    }

}
