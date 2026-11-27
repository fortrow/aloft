package io.extendedweb.aloft.lib.html.elements.js;
import io.extendedweb.aloft.lib.lang.base.AloftId;

import com.fortrow.jflux.crypto.Rand;
import com.fortrow.jflux.crypto.builtin.SHA;
import com.fortrow.jflux.todash.__;

public class JavaScriptVariableRef extends JavaScriptObject {

    private String key = null;
    private String var = null;
    private boolean constant = false;

    public JavaScriptVariableRef(boolean constant) {
        this.constant = constant;
        this.key = AloftId.casified(SHA.getSha1(Rand.secure(64)));
        this.set();
    }

    public JavaScriptVariableRef(String key, boolean constant) {
        this.constant = constant;
        this.key = key;
    }

    public boolean initialized() {
        return !__.empty(var);
    }

    @Override
    protected void create() {
        if(!constant) add("let " + var + " = ");
        else add("const " + var + " = ");
    }

    public void set() {
        this.var = AloftId.casified(SHA.getSha1(key));
    }

    public boolean match(String key) {
        return __.same(key, this.key);
    }

    public String key() {
        return key;
    }

    public String get() {
        return this.var;
    }

}
