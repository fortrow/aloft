package io.extendedweb.aloft.lib.http.supporting;

import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.lib.client.ClientInfo;
import io.extendedweb.aloft.lib.client.ClientSession;
import io.extendedweb.aloft.lib.http.protocol.responses.defined.ApplicationInfoResponse;
import io.extendedweb.aloft.lib.lang.structure.AloftPage;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib._AloftPage;
import io.extendedweb.aloft.lib.tests._TestProject;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.css.FontEndpoint;
import io.extendedweb.aloft.lib.html.elements.css.StylesheetEndpoint;
import io.extendedweb.aloft.lib.html.elements.js.AppJavaScript;
import io.extendedweb.aloft.lib.html.elements.js.ScriptEndpoint;

import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicReference;

public class Endpoint {

    protected RoutePath path;
    protected RequestType type;
    protected AloftRequestType internalType;
    protected VariableTree vars;
    protected AloftTheme theme;
    protected ArrayList<HtmlElement> staticFiles;
    protected AtomicReference<AppJavaScript> js;
    protected AppConfig config;
    protected RequestParams params;

    public Endpoint(RequestParams params, AppConfig config) {
        this.path = params.route().getPath();
        this.type = params.getRequestType();
        this.internalType = params.getInternalRequestType();
        this.vars = params.route().getPath().getVariables(params.getUriString());
        this.theme = config.getTheme();
        this.staticFiles = config.getStaticFiles();
        this.js = config.getAppJs();
        this.config = config;
        this.params = params;
    }

    public static Endpoint create(RequestParams params, AppConfig config) throws Exception {
        AloftRequestType internalType = params.getInternalRequestType();
        if(internalType == AloftRequestType.JAVASCRIPT_FILE) return new ScriptEndpoint(params, config, config.getStaticJavaScript(params.route().getPath().getPathString()));
        if(internalType == AloftRequestType.STYLESHEET_FILE) return new StylesheetEndpoint(params, config, config.getStaticStylesheet(params.route().getPath().getPathString()));
        if(internalType == AloftRequestType.FONT_FILE) return new FontEndpoint(params, config, config.getStaticFont(params.route().getPath().getPathString()));
        if(internalType == AloftRequestType.SERVER_SIDE_RENDERING) return new AloftPage(params, config, ((_AloftPage) params.route().instantiate()).root());
        if(internalType == AloftRequestType.APPLICATION_INFO) return new ApplicationInfoResponse(params, config);
        return null;
    }

    public RoutePath getPath() {
        return path;
    }
}
