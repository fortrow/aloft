package io.extendedweb.aloft.lib.tests.pages;

import io.extendedweb.aloft.lib._AloftPage;
import io.extendedweb.aloft.lib.lang.supporting.MountableComponent;
import io.extendedweb.aloft.lib.tests.components._MyLoginForm;

import java.lang.reflect.InvocationTargetException;

public class _TestProjectHome extends _AloftPage {

    public _TestProjectHome() {
        super(null, "Hello World", "/");
    }

    @Override
    protected MountableComponent buildTree() {
        System.err.println("TEST PROJECT HOME");
        return page(
                _MyLoginForm.class
        );
    }


}
