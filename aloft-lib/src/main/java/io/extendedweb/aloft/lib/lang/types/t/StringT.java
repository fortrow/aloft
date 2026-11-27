package io.extendedweb.aloft.lib.lang.types.t;

import io.extendedweb.aloft.lib.lang.types.base.T;
import io.extendedweb.aloft.lib.lang.types.base.V;
import io.extendedweb.aloft.lib.lang.types.v.NullV;
import io.extendedweb.aloft.lib.lang.types.v.StringV;
import com.fortrow.jflux.todash.__;

public class StringT extends T {
    @Override
    public V value(Object v) {
        if(v.getClass() != String.class) return new NullV();
        String str = String.valueOf(v);
        if(str.matches("^\".*\"$")) return new StringV(str.replace("\"", ""));
        return new StringV(str);
    }

}
