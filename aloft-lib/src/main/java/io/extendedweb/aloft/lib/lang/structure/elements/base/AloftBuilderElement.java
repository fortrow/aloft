package io.extendedweb.aloft.lib.lang.structure.elements.base;

import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;

public class AloftBuilderElement {

    private String key;
    private AloftElement element;

    public AloftBuilderElement(String key, AloftElement element) {
        this.key = key;
        this.element = element;
    }

    public String getKey() {
        return key;
    }

    public AloftElement getElement() {
        return element;
    }

}
