package io.extendedweb.aloft.lib.tests.elements;

import io.extendedweb.aloft.lib.AloftElementActions;
import io.extendedweb.aloft.lib.AloftElementListeners;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.structure.elements.types.InputAloftElement;
import io.extendedweb.aloft.lib._AloftElement;

import java.util.HashMap;

public class _MyPasswordFieldElement extends _AloftElement {

    private HashMap<String, Object> data = new HashMap<>();
    private String valueUid;

    @Override
    public AloftElement build(HashMap<String, Object> vars) {
        this.data = vars;
        InputAloftElement input = new InputAloftElement();
        valueUid = input.getId();
        input.setLabel("Password");
        input.setPlaceholder("Enter your password...");
        input.setHelpText("10 character minimum");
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
        return valueUid;
    }
}
