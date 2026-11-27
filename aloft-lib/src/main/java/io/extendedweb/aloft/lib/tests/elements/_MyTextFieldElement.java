package io.extendedweb.aloft.lib.tests.elements;

import io.extendedweb.aloft.lib.AloftElementActions;
import io.extendedweb.aloft.lib.AloftElementImpl;
import io.extendedweb.aloft.lib.AloftElementListeners;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.structure.elements.types.InputAloftElement;
import io.extendedweb.aloft.lib._AloftElement;

import java.util.HashMap;

public class _MyTextFieldElement extends _AloftElement implements AloftElementImpl {

    private HashMap<String, Object> data = new HashMap<>();

    @Override
    public AloftElement build(HashMap<String, Object> vars) {
        this.data = vars;
        InputAloftElement input = new InputAloftElement();
        input.setLabel("Email");
        input.setPlaceholder("Enter your email...");
        input.setHelpText("Please enter a valid email.");
        return input;
    }

    @Override
    public AloftElementActions[] elementActions() {
        return new AloftElementActions[0];
    }

    @Override
    public AloftElementListeners[] elementListeners() {
        return null;
    }

    @Override
    public String valueUid() {
        return null;
    }
}
