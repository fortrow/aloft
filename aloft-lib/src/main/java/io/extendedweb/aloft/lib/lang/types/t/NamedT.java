package io.extendedweb.aloft.lib.lang.types.t;

import io.extendedweb.aloft.lib.lang.types.base.T;
import io.extendedweb.aloft.lib.lang.types.base.V;
import io.extendedweb.aloft.lib.lang.types.v.NamedV;
import io.extendedweb.aloft.lib.lang.types.v.NullV;
import io.extendedweb.aloft.lib.lang.types.v.StringV;

public class NamedT extends T {

    String named;

    @Override
    public V value(Object v) {
        if(v.getClass() != String.class) return new NullV();
        String str = String.valueOf(v);
        return new NamedV(str);
    }

}
