package io.extendedweb.aloft.server.compiler.compile.supporting;

import io.extendedweb.aloft.lib.lang.structure.components.AloftComponent;
import io.extendedweb.aloft.lib.lang.types.base.T;
import io.extendedweb.aloft.lib.lang.types.base.V;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.compiler.exceptions.CompilerException;

import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicReference;

public class AloftComponentBuilder extends V {

    private AloftComponentNode root;
    private AtomicReference<ArrayList<AloftVariable>> variables;

    public AloftComponentBuilder(ContextContainer container, CompiledObjectsRegister register, AtomicReference<ArrayList<AloftVariable>> variables) throws CompilerException {
        this.root = new AloftComponentNode(container, register, variables);
    }

    public AloftComponentNode getRootNode() {
        return root;
    }

    @Override
    public <Any> Any get() {
        return (Any) root.component();
    }

    public <Any> Any get(CompiledObjectsRegister compiledObjectsRegister) {
        return (Any) root.build(compiledObjectsRegister, variables);
    }

    @Override
    public T type() {
        return null;
    }
}
