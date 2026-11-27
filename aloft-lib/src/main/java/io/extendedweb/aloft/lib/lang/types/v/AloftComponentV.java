package io.extendedweb.aloft.lib.lang.types.v;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.structure.components.AloftComponent;
import io.extendedweb.aloft.lib.lang.types.base.T;
import io.extendedweb.aloft.lib.lang.types.base.V;
import io.extendedweb.aloft.lib.lang.types.t.AloftComponentT;

public class AloftComponentV extends V {

    private AloftComponent component = null;

    public AloftComponentV() { }

    public AloftComponentV(AloftComponent component) {
        this.component = component;
    }

    @Override
    public <Any> Any get() {
        return (Any) component;
    }

    @Override
    public T type() {
        return new AloftComponentT();
    }
}
