package io.extendedweb.aloft.server.compiler.compile.supporting;

import io.extendedweb.aloft.lib.lang.types.base.V;
import io.extendedweb.aloft.lib.lang.types.t.AloftComponentT;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.compiler.exceptions.CompilerException;

import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicReference;

public class BuiltComponentContainerT extends AloftComponentT {

    @Override
    public V value(Object o) {
        return V.nothing();
    }

    public V value(ContextContainer ctx, CompiledObjectsRegister register, AtomicReference<ArrayList<AloftVariable>> variables) throws CompilerException {
        return new AloftComponentBuilder(ctx, register, variables);
    }

}
