package io.extendedweb.aloft.lib.lang.structure.listeners.types;

import io.extendedweb.aloft.lib.lang.structure.listeners.base.AloftListener;
import io.extendedweb.aloft.lib.html.elements.js.JavaScriptObject;
import io.extendedweb.aloft.lib.html.elements.js.JSOV;

import java.util.ArrayList;

public class AloftOnClickListener extends AloftListener {

    public AloftOnClickListener(JSOV...variables) {
        super(variables);
    }

    @Override
    protected JavaScriptObject create() {
        return buildBase("click");
    }

    @Override
    protected ArrayList<String> required(ArrayList<String> vars) {
        vars.add("function");
        vars.add("function-slot");
        return vars;
    }
}
