package io.extendedweb.aloft.server.compiler.compile.supporting;

import com.fortrow.jflux.todash.__;
import io.extendedweb.aloft.lib.lang.structure.components.AloftComponent;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperty;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.V;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

public class AloftComponentClass {

    private Class<?> c;
    private AloftComponent component;
    private AloftComponentNode rootNode;
    private Supplier<AloftComponent> factory;
    private AtomicReference<ArrayList<AloftVariable>> variables = new AtomicReference<>();

    public AloftComponentClass(Class<? extends AloftElement> c) {
        try {
            this.c = c;
            Constructor<? extends AloftElement> construct = c.getConstructor();
            AloftElement el = construct.newInstance();
            this.component = el;
            this.factory = () -> {
                try {
                    return construct.newInstance();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            };
            this.variables.set(parseVariables(el.getProperties().all()));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public AloftComponentClass(Class<? extends AloftElement> c, String subtype) {
        try {
            this.c = c;
            Constructor<? extends AloftElement> construct = c.getConstructor(String.class);
            AloftElement el = construct.newInstance(subtype);
            this.component = el;
            this.factory = () -> {
                try {
                    return construct.newInstance(subtype);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            };
            this.variables.set(parseVariables(el.getProperties().all()));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public AloftComponentClass(AloftComponentBuilder component, CompiledObjectsRegister register, AtomicReference<ArrayList<AloftVariable>> variables) {
        this.c = AloftComponent.class;
        this.rootNode = component.getRootNode();
        this.component = component.get(register);
        this.factory = () -> component.get(register);
        this.variables = variables;
    }

    public AloftComponentClass(AloftComponent component, CompiledObjectsRegister register, AtomicReference<ArrayList<AloftVariable>> variables) {
        this.c = AloftComponent.class;
        this.component = component;
        this.factory = () -> component;
        this.variables = variables;
        register.getComponentsRegister().put(component.getName(), this);
    }

    public AloftComponentClass(Supplier<AloftComponent> factory, AtomicReference<ArrayList<AloftVariable>> variables) {
        this.c = AloftComponent.class;
        this.factory = factory;
        this.component = factory.get();
        this.variables = variables;
    }

    public ArrayList<AloftVariable> getVariables() {
        if (!__.isset(variables.get())) return new ArrayList<>();
        return variables.get();
    }

    public AloftComponent getComponent() {
        return this.component;
    }

    public AloftComponentNode getRootNode() {
        return this.rootNode;
    }

    public AloftComponent newComponentInstance() {
        return factory != null ? factory.get() : this.component;
    }

    private ArrayList<AloftVariable> parseVariables(ArrayList<AtomicReference<AloftObjectProperty>> properties) {
        ArrayList<AloftVariable> vars = new ArrayList<>();
        for (AtomicReference<AloftObjectProperty> p : properties) {
            AloftObjectProperty prop = p.get();
            AloftAccess.AloftAccessType access = prop.isRequired()
                    ? AloftAccess.AloftAccessType.PUBLIC_REQUIRED
                    : AloftAccess.AloftAccessType.PUBLIC;
            vars.add(new AloftVariable(access, prop.getName(), prop.type(), V.unset(), true, this.component.getComponentName()));
        }
        return vars;
    }

}
