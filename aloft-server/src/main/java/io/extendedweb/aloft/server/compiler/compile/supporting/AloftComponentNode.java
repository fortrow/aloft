package io.extendedweb.aloft.server.compiler.compile.supporting;

import com.fortrow.jflux.todash.__;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftComponent;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperty;
import io.extendedweb.aloft.lib.lang.types.base.V;
import io.extendedweb.aloft.lib.lang.types.v.AloftComponentV;
import io.extendedweb.aloft.server.compiler.compile.base.TypeCompiler;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.compiler.exceptions.CompilerException;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

public class AloftComponentNode {

    private final String name;
    private String htmlId;
    private final ArrayList<AloftComponentProperty> properties = new ArrayList<>();
    private final ArrayList<AloftComponentNode> children = new ArrayList<>();
    private final ArrayList<AloftComponentNode> arrayChildren = new ArrayList<>();
    private final java.util.LinkedHashMap<String, AloftComponentNode> namedChildNodes = new java.util.LinkedHashMap<>();
    private final AloftComponentClass thisComponent;

    public AloftComponentNode(ContextContainer container, CompiledObjectsRegister register, AtomicReference<ArrayList<AloftVariable>> variables) throws CompilerException {
        AloftParser.Component_treeContext ctx = (AloftParser.Component_treeContext) container.context();
        AloftParser.Var_nameContext varCtx = ctx.var_name();
        this.name = varCtx.getText();
        this.thisComponent = register.getComponent(this.name);
        if (!__.isset(this.thisComponent)) {
            new ContextContainer(varCtx, container.getFile()).e(
                    "Component or element '" + this.name + "' not found within scope.",
                    CompilerException.ExceptionType.CRITICAL
            );
        }

        ArrayList<AloftVariable> vars = this.thisComponent.getVariables();
        List<AloftParser.PropertyContext> passedProps = new ArrayList<>();
        if (__.isset(ctx.component_tree_args())) {
            for (AloftParser.Component_tree_argContext arg : ctx.component_tree_args().component_tree_arg()) {
                if (__.isset(arg.property())) {
                    passedProps.add(arg.property());
                } else if (__.isset(arg.html_element())) {
                    this.htmlId = arg.html_element().getText();
                }
            }
        }

        Set<String> requiredNames = new LinkedHashSet<>();
        for (AloftVariable variable : vars) {
            if (variable.isRequired()) {
                requiredNames.add(variable.getIdentifier());
            }
        }
        Set<String> providedNames = new LinkedHashSet<>();
        Set<String> universalReactiveProps = Set.of("show", "visibleIf", "repeat", "forEach", "as", "bind", "staticBind");

        for (AloftParser.PropertyContext property : passedProps) {
            AloftParser.Property_nameContext nameCtx = property.property_name();
            String propName = nameCtx.getText();
            AloftVariable variable = findVariable(vars, propName);

            if (!__.isset(variable)) {
                if (universalReactiveProps.contains(propName)) {
                    String rawVal = extractReactivePropString(property.property_value());
                    this.properties.add(new AloftComponentProperty(propName, new io.extendedweb.aloft.lib.lang.types.v.StringV(rawVal)));
                    providedNames.add(propName);
                    continue;
                }
                new ContextContainer(nameCtx, container.getFile()).e(
                        "Property '" + propName + "' not found on component/element '" + this.name + "'.",
                        CompilerException.ExceptionType.CRITICAL
                );
                continue;
            }
            providedNames.add(propName);

            ArrayList<AloftVariable> currentVars = variables.get() == null ? new ArrayList<>() : variables.get();
            ArrayList<AloftVariable> nextVars = new ArrayList<>(currentVars);

            AloftParser.Property_valueContext valueCtx = property.property_value();
            if (__.isset(valueCtx.component_tree())) {
                ContextContainer ctxContainer = new ContextContainer(valueCtx.component_tree(), container.getFile());
                AloftComponentNode node = new AloftComponentNode(ctxContainer, register, variables);
                AloftComponent component = node.build(register, variables);
                AloftComponentV componentV = new AloftComponentV(component);
                this.properties.add(new AloftComponentProperty(propName, componentV));
                this.namedChildNodes.put(propName, node);
                this.children.add(node);
            } else if ("children".equals(propName) && __.isset(valueCtx.array())) {
                for (AloftParser.Property_valueContext elemCtx : valueCtx.array().property_value()) {
                    if (__.isset(elemCtx.component_tree())) {
                        ContextContainer ctxContainer = new ContextContainer(elemCtx.component_tree(), container.getFile());
                        AloftComponentNode childNode = new AloftComponentNode(ctxContainer, register, variables);
                        this.arrayChildren.add(childNode);
                        this.children.add(childNode);
                    }
                }
            } else if (isReactiveExpressionProp(valueCtx)) {
                String exprText = normalizeReactiveExpression(valueCtx.getText());
                this.properties.add(new AloftComponentProperty(propName, new io.extendedweb.aloft.lib.lang.types.v.StringV(exprText)));
            } else {
                V compiledVal = TypeCompiler.compile(variable.getType(), new ContextContainer(valueCtx, container.getFile()), register, variables);
                this.properties.add(new AloftComponentProperty(propName, compiledVal));
                for (AloftVariable v : nextVars) {
                    v.next(this.name);
                }
                variables.set(nextVars);
            }
        }

        for (String req : requiredNames) {
            if (!providedNames.contains(req)) {
                new ContextContainer(varCtx, container.getFile()).e(
                        "Missing required property '" + req + "' on component/element '" + this.name + "'.",
                        CompilerException.ExceptionType.CRITICAL
                );
            }
        }
    }

    private static boolean isReactiveExpressionProp(AloftParser.Property_valueContext valueCtx) {
        if (!__.isset(valueCtx) || !__.isset(valueCtx.expression())) return false;
        AloftParser.ExpressionContext expr = valueCtx.expression();
        return (expr instanceof AloftParser.StaticMemberExprContext)
                || (expr instanceof AloftParser.MemberExprContext m && "this".equals(m.expression().getText()));
    }

    private static String normalizeReactiveExpression(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        if (t.startsWith("this.")) return "${" + t.substring(5) + "}";
        if (t.contains("::")) return "${" + t.replace("::", ".") + "}";
        return "${" + t + "}";
    }

    private static String extractReactivePropString(AloftParser.Property_valueContext valueCtx) {
        if (!__.isset(valueCtx)) return "";
        String raw = valueCtx.getText().trim();
        if ((raw.startsWith("\"") && raw.endsWith("\"")) || (raw.startsWith("'") && raw.endsWith("'"))) {
            return raw.substring(1, raw.length() - 1);
        }
        if (raw.startsWith("this.")) return raw.substring(5);
        return raw.replace("::", ".");
    }

    private AloftVariable findVariable(List<AloftVariable> vars, String propName) {
        for (AloftVariable v : vars) {
            if (v.isCurrent(this.name, propName)) return v;
        }
        for (AloftVariable v : vars) {
            if (__.same(v.getIdentifier(), propName)) return v;
        }
        return null;
    }

    public String getName() { return name; }
    public String getHtmlId() { return htmlId; }
    public List<AloftComponentProperty> getProperties() { return Collections.unmodifiableList(properties); }
    public List<AloftComponentNode> getChildren() { return Collections.unmodifiableList(children); }
    public List<AloftComponentNode> getArrayChildren() { return Collections.unmodifiableList(arrayChildren); }
    public java.util.Map<String, AloftComponentNode> getNamedChildNodes() { return Collections.unmodifiableMap(namedChildNodes); }

    public AloftComponent build(CompiledObjectsRegister register, AtomicReference<ArrayList<AloftVariable>> variables) {
        AloftComponent c = thisComponent != null ? thisComponent.newComponentInstance() : null;
        if (__.isset(c)) {
            c.setVars(getComponentVars());
            for (AloftComponentNode childNode : arrayChildren) {
                c.addChild(childNode.build(register, variables));
            }
            return c;
        }
        return component();
    }

    public AloftComponent build(CompiledObjectsRegister register) {
        return build(register, new AtomicReference<>());
    }

    public AloftComponent component() {
        return new AloftComponent() {
            @Override
            public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
                AloftComponent c = thisComponent.getComponent();
                c.setVars(getComponentVars());
                return c.create(theme, mapper);
            }

            @Override
            public String getName() {
                return name;
            }
        };
    }

    private ArrayList<AtomicReference<AloftObjectProperty>> getComponentVars() {
        ArrayList<AtomicReference<AloftObjectProperty>> vars = new ArrayList<>();
        for (AloftComponentProperty prop : properties) {
            vars.add(prop.getSupportingClass());
        }
        return vars;
    }

    public static class AloftComponentProperty {
        private final String name;
        private V value;
        private boolean hasConditions = false;
        private AloftRenderConditions conditions = null;

        public AloftComponentProperty(String name, AloftRenderConditions conditions) {
            this.name = name;
            this.conditions = conditions;
            this.hasConditions = true;
        }

        public AloftComponentProperty(String name, V value) {
            this.name = name;
            this.value = value;
        }

        public V getValue() {
            if (hasConditions) return conditions.val();
            return value;
        }

        public String getName() {
            return name;
        }

        public AtomicReference<AloftObjectProperty> getSupportingClass() {
            return new AtomicReference<>(new AloftObjectProperty(name, value));
        }
    }

}
