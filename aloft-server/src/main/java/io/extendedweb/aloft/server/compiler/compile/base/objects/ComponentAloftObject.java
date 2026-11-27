package io.extendedweb.aloft.server.compiler.compile.base.objects;

import com.fortrow.jflux.todash.__;
import org.antlr.v4.runtime.ParserRuleContext;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftComponent;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.server.compiler.compile.base.AloftFunctionCompiler;
import io.extendedweb.aloft.server.compiler.compile.base.AloftFunctionContainer;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.compiler.compile.supporting.*;
import io.extendedweb.aloft.server.compiler.exceptions.CompilerException;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Compiled representation of a {@code component Name [is layout] { ... }} declaration.
 *
 * <p>Supports:
 * <ul>
 *   <li>Required ({@code *prop type}) and optional ({@code prop type}) component state/props</li>
 *   <li>{@code mount:} (or {@code root:}) declarative element/component tree</li>
 *   <li>{@code is layout} modifier for reusable page layouts</li>
 *   <li>{@code slot}, {@code update}, {@code callable}, {@code CallableName::callable}, and regular methods</li>
 * </ul>
 */
public class ComponentAloftObject extends AloftObject {

    private AloftComponentClass mount;
    private boolean layout;
    private List<io.extendedweb.aloft.server.compiler.compile.base.AloftStaticListener> staticListeners;

    public ComponentAloftObject(ParserRuleContext ctx, CompiledObjectsRegister register, File file) throws CompilerException {
        super(ctx, register, file);
    }

    public static ComponentAloftObject createIf(List<AloftParser.SyntaxContext> root, CompiledObjectsRegister register, int index, File file) throws CompilerException {
        AloftParser.ComponentContext compCtx = root.get(index).component();
        if (!__.isset(compCtx)) return null;
        return new ComponentAloftObject(compCtx, register, file);
    }

    @Override
    public void properties(ArrayList<AloftObjectProperty> properties) { }

    @Override
    public boolean allowsWildcardProperties() {
        return false;
    }

    @Override
    public String namedVar() {
        return "var_name";
    }

    @Override
    public void compile(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) throws CompilerException {
        this.mount = null;
        this.layout = (ctx instanceof AloftParser.ComponentContext compCtx) && __.isset(compCtx.LAYOUT_KEYWORD());

        parseVariables(syntax, register);
        parseFunctions(syntax, register);
        parseQueries(syntax, register);
        parseProperties(syntax, register);

        if (this.mount == null) {
            this.mount = createEmptyComponentClass(register);
        }

        attachCallableFunctions(register);
        register.registerComponent(this, new ContextContainer(ctx, file));
        register.getComponentsRegister().register(getName(), this.mount);
        register.register(ComponentAloftObject.class, this, new ContextContainer(ctx, file));
    }

    protected void attachCallableFunctions(CompiledObjectsRegister register) {
        for (AloftFunctionContainer fn : functions) {
            if (fn.isCallable() && fn.getCallableTarget() != null) {
                register.attachCallableFunction(fn.getCallableTarget(), fn);
            }
        }
    }

    private AloftComponentClass createEmptyComponentClass(CompiledObjectsRegister register) {
        final String compName = getName();
        final List<AloftVariable> declared = getDeclaredVariables();
        AloftComponent empty = new AloftComponent() {
            @Override
            public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
                return createElement("div");
            }

            @Override
            public String getName() {
                return compName;
            }

            @Override
            public AloftObjectProperties getProperties() {
                AloftObjectProperties props = new AloftObjectProperties();
                for (AloftVariable v : declared) {
                    props.put(v.getIdentifier(), v.getType(), v.isRequired());
                }
                return props;
            }
        };
        return new AloftComponentClass(empty, register, variables);
    }

    @Override
    public void parseFunctions(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) throws CompilerException {
        for (AloftParser.SyntaxContext stmt : syntax) {
            AloftParser.SlotContext fCtx = stmt.slot();
            if (!__.isset(fCtx)) continue;
            AloftFunctionContainer func = AloftFunctionCompiler.compile(this, fCtx, register);
            if (__.isset(func)) functions.add(func);
            else new ContextContainer(fCtx, file).e("Duplicate slot name.", CompilerException.ExceptionType.FATAL);
        }
        for (AloftParser.SyntaxContext stmt : syntax) {
            AloftParser.UpdateContext fCtx = stmt.update();
            if (!__.isset(fCtx)) continue;
            AloftFunctionContainer func = AloftFunctionCompiler.compile(this, fCtx, register);
            if (__.isset(func)) functions.add(func);
            else new ContextContainer(fCtx, file).e("Duplicate update function name.", CompilerException.ExceptionType.FATAL);
        }
        for (AloftParser.SyntaxContext stmt : syntax) {
            AloftParser.FunctionContext fCtx = stmt.function();
            if (!__.isset(fCtx)) continue;
            AloftFunctionContainer func = AloftFunctionCompiler.compile(this, fCtx, register, false);
            if (__.isset(func)) functions.add(func);
            else new ContextContainer(fCtx, file).e("Duplicate function name.", CompilerException.ExceptionType.FATAL);
        }
        if (this.staticListeners == null) this.staticListeners = new ArrayList<>();
        for (AloftParser.SyntaxContext stmt : syntax) {
            AloftParser.Static_listenerContext sl = stmt.static_listener();
            if (!__.isset(sl)) continue;
            List<AloftParser.Var_nameContext> vns = sl.var_name();
            String targetModel = vns.size() >= 2 ? vns.get(0).getText() : null;
            String fieldName = vns.size() >= 2 ? vns.get(1).getText() : vns.get(0).getText();
            List<String> params = new ArrayList<>();
            if (__.isset(sl.var_args()) && __.isset(sl.var_args().param_decl_items())) {
                for (AloftParser.Param_declContext pd : sl.var_args().param_decl_items().param_decl()) {
                    params.add(__.isset(pd.var_name()) ? pd.var_name().getText() : pd.html_element().getText());
                }
            }
            this.staticListeners.add(new io.extendedweb.aloft.server.compiler.compile.base.AloftStaticListener(
                    getName(), targetModel, fieldName, params, sl.function_curly_block()));
        }
    }

    public List<io.extendedweb.aloft.server.compiler.compile.base.AloftStaticListener> getStaticListeners() {
        return staticListeners == null ? Collections.emptyList() : Collections.unmodifiableList(staticListeners);
    }

    @Override
    public void parseProperties(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) throws CompilerException {
        Set<String> seen = new LinkedHashSet<>();
        for (AloftParser.SyntaxContext stmt : syntax) {
            if (__.isset(stmt.STATEMENT_END())) continue;
            AloftParser.PropertyContext pCtx = stmt.property();
            if (!__.isset(pCtx)) continue;

            AloftParser.Property_nameContext varCtx = pCtx.property_name();
            String propName = varCtx.getText();
            ContextContainer errCtx = new ContextContainer(pCtx, file);

            if (!__.same(propName, "mount") && !__.same(propName, "root")) {
                errCtx.e("Invalid property '" + propName + "' in component " + getName()
                        + ". Only 'mount' (or 'root') is allowed.", CompilerException.ExceptionType.CRITICAL);
                continue;
            }
            if (!seen.add("mount")) {
                errCtx.e("Duplicate mount/root tree in component " + getName() + ".", CompilerException.ExceptionType.CRITICAL);
                continue;
            }
            AloftParser.Component_treeContext componentCtx = pCtx.property_value().component_tree();
            if (!__.isset(componentCtx)) {
                errCtx.e("Component '" + getName() + "' " + propName + " value must be a component/element tree.",
                        CompilerException.ExceptionType.FATAL);
                continue;
            }
            AloftComponentBuilder builder = (AloftComponentBuilder) new BuiltComponentContainerT()
                    .value(new ContextContainer(componentCtx, file), register, variables);
            this.mount = new AloftComponentClass(builder, register, variables);
        }
    }

    @Override
    public void parseVariables(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) {
        for (AloftParser.SyntaxContext stmt : syntax) {
            AloftParser.Declare_variableContext declareCtx = stmt.declare_variable();
            if (!__.isset(declareCtx)) continue;
            ArrayList<AloftVariable> vars = AloftVariable.fromContext(declareCtx, getName());
            ArrayList<AloftVariable> current = variables.get() == null ? new ArrayList<>() : variables.get();
            current.addAll(vars);
            variables.set(current);
        }
    }

    public boolean isLayout() { return layout; }
    public AloftComponentClass getMountClass() { return mount; }
    public AloftComponent getMountComponent() { return mount == null ? null : mount.getComponent(); }
    public AloftComponentNode getMountNode() { return mount == null ? null : mount.getRootNode(); }

    public List<AloftVariable> getDeclaredVariables() {
        ArrayList<AloftVariable> v = variables.get();
        return v == null ? Collections.emptyList() : Collections.unmodifiableList(v);
    }

    public List<AloftFunctionContainer> getFunctionContainers() {
        return Collections.unmodifiableList(functions);
    }

    public List<AloftFunctionContainer> getSlotFunctions() {
        return functions.stream().filter(AloftFunctionContainer::isSlot).toList();
    }

    public List<AloftFunctionContainer> getUpdateFunctions() {
        return functions.stream().filter(AloftFunctionContainer::isUpdate).toList();
    }

    public List<AloftFunctionContainer> getCallableFunctions() {
        return functions.stream().filter(AloftFunctionContainer::isCallable).toList();
    }

    @Override
    public ArrayList<String> imports() {
        ArrayList<String> list = new ArrayList<>();
        list.add("io.extendedweb.aloft.lib.lang.structure.components.AloftComponent");
        return list;
    }

    @Override
    public String extendsClassName() {
        return "AloftComponent";
    }

    @Override
    public String[] constructorArgs() {
        return new String[0];
    }

    public static String getMethod() {
        return "component";
    }

    public static Class<?> getContextClass() {
        return AloftParser.ComponentContext.class;
    }

    public static Class<?> getObjectClass() {
        return AloftComponent.class;
    }
}
