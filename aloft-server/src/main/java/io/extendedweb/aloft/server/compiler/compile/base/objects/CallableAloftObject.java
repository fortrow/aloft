package io.extendedweb.aloft.server.compiler.compile.base.objects;

import com.fortrow.jflux.todash.__;
import org.antlr.v4.runtime.ParserRuleContext;
import io.extendedweb.aloft.server.compiler.compile.base.AloftFunctionContainer;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftObject;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftObjectProperty;
import io.extendedweb.aloft.server.compiler.compile.supporting.ContextContainer;
import io.extendedweb.aloft.server.compiler.exceptions.CompilerException;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Compiled representation of a {@code callable} API endpoint block.
 */
public class CallableAloftObject extends AloftObject {

    private String httpMethod;
    private String resourcePath;
    private String usingModel;
    private String format;
    private List<String> middlewareNames;
    private List<AloftFunctionContainer> attachedFunctions;

    public CallableAloftObject(ParserRuleContext ctx, CompiledObjectsRegister register, File file) throws CompilerException {
        super(ctx, register, file);
    }

    public static CallableAloftObject createIf(List<AloftParser.SyntaxContext> root, CompiledObjectsRegister register, int index, File file) throws CompilerException {
        AloftParser.CallableContext callableCtx = root.get(index).callable();
        if (!__.isset(callableCtx)) return null;
        return new CallableAloftObject(callableCtx, register, file);
    }

    @Override
    public void properties(ArrayList<AloftObjectProperty> properties) { }

    @Override
    public boolean allowsWildcardProperties() {
        return true;
    }

    @Override
    public String namedVar() {
        return "callable_name";
    }

    @Override
    public void compile(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) throws CompilerException {
        this.httpMethod = "POST";
        this.resourcePath = null;
        this.usingModel = null;
        this.format = "json";
        this.middlewareNames = new ArrayList<>();
        this.attachedFunctions = new ArrayList<>();

        if (ctx instanceof AloftParser.CallableContext callableCtx && __.isset(callableCtx.middleware_list())) {
            for (AloftParser.Var_nameContext mw : callableCtx.middleware_list().var_name()) {
                this.middlewareNames.add(mw.getText());
            }
        }

        parseVariables(syntax, register);
        parseFunctions(syntax, register);
        parseQueries(syntax, register);
        parseProperties(syntax, register);

        ContextContainer cc = new ContextContainer(ctx, file);
        register.register(CallableAloftObject.class, this, cc);
        register.registerCallable(this, cc);
    }

    @Override
    public void parseProperties(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) throws CompilerException {
        for (AloftParser.SyntaxContext stmt : syntax) {
            AloftParser.PropertyContext pCtx = stmt.property();
            if (!__.isset(pCtx)) continue;
            String key = pCtx.property_name().getText();
            String val = unquote(pCtx.property_value().getText());
            switch (key) {
                case "method" -> this.httpMethod = val.toUpperCase(Locale.ROOT);
                case "resource" -> this.resourcePath = val;
                case "using" -> this.usingModel = val;
                case "format" -> this.format = val.toLowerCase(Locale.ROOT);
                default -> { }
            }
        }
    }

    public String getHttpMethod() { return httpMethod; }
    public String getResourcePath() { return resourcePath; }
    public String getUsingModel() { return usingModel; }
    public String getFormat() { return format; }
    public List<String> getMiddlewareNames() { return Collections.unmodifiableList(middlewareNames); }

    public void attachFunction(AloftFunctionContainer fn) {
        if (fn != null) this.attachedFunctions.add(fn);
    }

    public List<AloftFunctionContainer> getAttachedFunctions() {
        return Collections.unmodifiableList(attachedFunctions);
    }

    public List<AloftFunctionContainer> getFunctionContainers() {
        return Collections.unmodifiableList(functions);
    }

    @Override
    public ArrayList<String> imports() { return null; }

    @Override
    public String extendsClassName() { return null; }

    @Override
    public String[] constructorArgs() { return new String[0]; }

    public static String getMethod() { return "callable"; }
    public static Class<?> getContextClass() { return AloftParser.CallableContext.class; }
    public static Class<?> getObjectClass() { return null; }

    private static String unquote(String raw) {
        if (raw == null || raw.length() < 2) return raw;
        char first = raw.charAt(0);
        char last = raw.charAt(raw.length() - 1);
        if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
            return raw.substring(1, raw.length() - 1);
        }
        return raw;
    }
}
