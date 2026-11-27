package io.extendedweb.aloft.lib.lang.types.t;

import io.extendedweb.aloft.lib.lang.types.base.T;
import io.extendedweb.aloft.lib.lang.types.base.V;
import io.extendedweb.aloft.lib.lang.types.v.BooleanV;

public class BooleanT extends T {
    @Override
    public V value(Object v) {
        if (v instanceof BooleanV bv) return bv;
        if (v instanceof Boolean b) return new BooleanV(b);
        if (v instanceof String s) return new BooleanV(Boolean.parseBoolean(s.trim()));
        return new BooleanV(false);
    }
}
