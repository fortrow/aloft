package io.extendedweb.aloft.lib;

import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;

import java.util.HashMap;

public abstract class _AloftElement implements AloftElementImpl {
    public abstract AloftElement build(HashMap<String, Object> vars);
}
