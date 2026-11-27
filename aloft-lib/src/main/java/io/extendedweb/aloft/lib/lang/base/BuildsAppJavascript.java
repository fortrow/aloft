package io.extendedweb.aloft.lib.lang.base;

import io.extendedweb.aloft.lib.html.elements.js.AppJavaScript;

import java.util.concurrent.atomic.AtomicReference;

public interface BuildsAppJavascript {
    void javascript(AtomicReference<AppJavaScript> js);
}
