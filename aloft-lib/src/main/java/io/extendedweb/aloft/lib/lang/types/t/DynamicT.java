package io.extendedweb.aloft.lib.lang.types.t;

import io.extendedweb.aloft.lib.lang.types.base.T;
import io.extendedweb.aloft.lib.lang.types.base.V;
import io.extendedweb.aloft.lib.lang.types.v.*;
import com.fortrow.jflux.todash.__;

public class DynamicT extends T {

    @Override
    public V value(Object v) {
        if(v instanceof DynamicV) return ((DynamicV) v).get();
        if(v instanceof V) return new DynamicV((V) v);
        return new DynamicV(v);
    }

}
