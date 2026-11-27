package io.extendedweb.aloft.lib.lang.types.v;

import io.extendedweb.aloft.lib.lang.types.base.T;
import io.extendedweb.aloft.lib.lang.types.base.V;
import io.extendedweb.aloft.lib.lang.types.t.BooleanT;

public class BooleanV extends V {

    private final boolean value;

    public BooleanV(boolean value) {
        this.value = value;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <Any> Any get() {
        return (Any) Boolean.valueOf(value);
    }

    @Override
    public T type() {
        return new BooleanT();
    }

}
