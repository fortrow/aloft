package io.extendedweb.aloft.lib.lang.types.base;

import io.extendedweb.aloft.lib._AloftModel;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftInstance;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftStyleInstance;
import io.extendedweb.aloft.lib.lang.types.t.*;
import io.extendedweb.aloft.lib.lang.types.v.NullV;
import com.fortrow.jflux.todash.__;

public class A {

    public enum Scope {
        SERVER_SIDE,
        MUTUAL,
        CLIENT_SIDE
    }

    private Scope scope;

    public A(Scope scope) {
        this.scope = scope;
    }

    public Scope getScope() {
        return this.scope;
    }

}
