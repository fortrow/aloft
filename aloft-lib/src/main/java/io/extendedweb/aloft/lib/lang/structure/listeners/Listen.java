package io.extendedweb.aloft.lib.lang.structure.listeners;

import io.extendedweb.aloft.lib.lang.structure.listeners.base.AloftListener;
import io.extendedweb.aloft.lib.lang.structure.listeners.types.AloftOnClickListener;

public class Listen {

    public static AloftListener onClick() {
        return new AloftOnClickListener();
    }

}
