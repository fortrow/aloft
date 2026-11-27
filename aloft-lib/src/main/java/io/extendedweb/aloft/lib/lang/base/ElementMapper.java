package io.extendedweb.aloft.lib.lang.base;

import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import com.fortrow.jflux.todash.__;

public class ElementMapper {

    private ElementNode root = null;
    private ElementNode active = null;
    private boolean debug = false;
    private AppConfig config;

    public ElementMapper(boolean debug, AppConfig config) {
        this.debug = debug;
        this.config = config;
        System.out.println("COMPLETE");
    }

    public void iterate(HtmlElement el) {
        if(!__.isset(this.active)) {
            this.root = new ElementNode(el, debug);
            this.active = this.root;
        }
        this.active = this.active.iterate(el, debug);
    }

    public void addElementExtensions(AloftElement element) {
        if(!__.isset(config)) return;
        this.config.addElementExtensions(element);;
    }

}
