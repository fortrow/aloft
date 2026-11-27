package io.extendedweb.aloft.lib;

import io.extendedweb.aloft.lib.http.supporting.Route;
import io.extendedweb.aloft.lib.http.supporting.VariableTree;
import com.fortrow.jflux.todash.__;

public class _AloftRoute {

    private String path = null;
    private String requestType = null;
    private VariableTree vars = null;
    private Class<?> c = null;
    private Route resolvedRoute = null;

    public _AloftRoute(Route route) {
        this.resolvedRoute = route;
        if (route != null) {
            this.path = route.getPath() == null ? null : route.getPath().getPathString();
            this.requestType = route.getRequestTypeString();
        }
    }

    public _AloftRoute(String path, String requestType, Class<?> c) {
        this.path = path;
        this.requestType = requestType;
        this.c = c;
    }

    public _AloftRoute(String path, String requestType, VariableTree vars) {
        this.path = path;
        this.requestType = requestType;
        this.vars = vars;
    }

    public Route getRoute() {
        if (__.isset(this.resolvedRoute)) return this.resolvedRoute;
        if(__.isset(this.vars)) return new Route(this.path, this.requestType, this.vars, this.c);
        return new Route(this.path, this.requestType, this.c);
    }

}
