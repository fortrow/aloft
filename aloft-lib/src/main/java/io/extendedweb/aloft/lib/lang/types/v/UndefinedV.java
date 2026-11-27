package io.extendedweb.aloft.lib.lang.types.v;

import io.extendedweb.aloft.lib.lang.types.base.T;
import io.extendedweb.aloft.lib.lang.types.base.V;

public class UndefinedV extends V {

    @Override
    public <Any> Any get() {
        return null;
    }

    @Override
    public T type() {
        return null;
    }
}
