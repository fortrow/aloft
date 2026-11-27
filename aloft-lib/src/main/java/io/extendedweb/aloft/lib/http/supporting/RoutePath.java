package io.extendedweb.aloft.lib.http.supporting;

import com.fortrow.jflux.todash.__;

import java.util.ArrayList;

public class RoutePath {

    private final ArrayList<RouteSegment> segments = new ArrayList<>();
    private boolean hasWildcard = false;
    private VariableTree vars = new VariableTree();

    public RoutePath(String path) {
        this.segments.addAll(getList(path));
    }

    public RoutePath(String path, VariableTree vars) {
        this.segments.addAll(getList(path));
        this.vars = vars;
    }

    public boolean matches(String path) {
        if (path == null) return false;
        ArrayList<RouteSegment> incoming = getList(path);
        if (incoming.size() != this.segments.size()) return false;
        for (int i = 0; i < this.segments.size(); i++) {
            RouteSegment pattern = this.segments.get(i);
            if (pattern.isWildcard()) continue;
            if (!__.same(incoming.get(i).getValue(), pattern.getValue())) return false;
        }
        return true;
    }

    public VariableTree getVariables(String path) {
        ArrayList<RouteSegment> incoming = getList(path);
        int varIndex = 0;
        for (int i = 0; i < Math.min(incoming.size(), this.segments.size()); i++) {
            RouteSegment segment = this.segments.get(i);
            if (segment.isWildcard()) {
                vars.getByIndex(varIndex).setValue(incoming.get(i).getValue());
                varIndex++;
            }
        }
        return vars;
    }

    public boolean hasWildcard() {
        return hasWildcard;
    }

    public String getPathString() {
        if (segments.size() == 1 && "/".equals(segments.get(0).getValue())) return "/";
        StringBuilder path = new StringBuilder("/");
        for (int i = 0; i < segments.size(); i++) {
            if (i > 0) path.append('/');
            if (segments.get(i).isWildcard()) path.append('*');
            else path.append(segments.get(i).getValue());
        }
        return path.toString();
    }

    public String getPathWithVars() {
        return getPathString();
    }

    public ArrayList<RouteSegment> getList(String path) {
        ArrayList<RouteSegment> result = new ArrayList<>();
        if (path == null || path.isEmpty() || "/".equals(path)) {
            result.add(new RouteSegment("/", false));
            return result;
        }
        String normalized = path;
        while (normalized.length() > 1 && normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        if ("/".equals(normalized)) {
            result.add(new RouteSegment("/", false));
            return result;
        }
        if (normalized.charAt(0) == '/') normalized = normalized.substring(1);
        String[] arr = normalized.split("/");
        for (String segment : arr) {
            if (segment.isEmpty()) continue;
            boolean isWildcard = __.same(segment, "*") || (segment.startsWith("{") && segment.endsWith("}")) || segment.startsWith(":");
            if (isWildcard) {
                this.hasWildcard = true;
                result.add(new RouteSegment(true));
            } else {
                result.add(new RouteSegment(segment));
            }
        }
        if (result.isEmpty()) {
            result.add(new RouteSegment("/", false));
        }
        return result;
    }

    public static class RouteSegment {

        private boolean wildcard = false;
        private String value;

        public RouteSegment() { }

        public RouteSegment(String value) {
            this.value = value;
        }

        public RouteSegment(String value, boolean isWildcard) {
            this.value = value;
            this.wildcard = isWildcard;
        }

        public RouteSegment(boolean isWildcard) {
            this.wildcard = isWildcard;
        }

        public void setValue(String value) {
            this.value = value;
        }

        public void setAsWildcard() {
            this.wildcard = true;
        }

        public String getValue() {
            return value;
        }

        public boolean isWildcard() {
            return wildcard;
        }

        public boolean hasValue() {
            return __.isset(value);
        }

    }

}
