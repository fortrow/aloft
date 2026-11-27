package io.extendedweb.aloft.server.compiler.ir;

import io.extendedweb.aloft.lib.lang.types.base.V;
import io.extendedweb.aloft.lib.lang.types.v.AloftComponentV;
import io.extendedweb.aloft.lib.lang.types.v.NullV;
import io.extendedweb.aloft.lib.lang.types.v.UndefinedV;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftComponentNode;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Target-neutral immutable UI AST node shared by Web, Desktop Java, Android Java, and Apple SwiftUI emitters.
 */
public final class UiNodeIR {

    private static final Set<String> EVENT_PROPS = Set.of(
            "onClick", "onInput", "onChange", "onSubmit", "onFocus", "onBlur"
    );

    private final String elementType;
    private final String explicitId;
    private final boolean customComponent;
    private final boolean slot;
    private final Map<String, Object> props;
    private final Map<String, String> eventHandlers;
    private final String bindTarget;
    private final Map<String, UiNodeIR> namedChildren;
    private final List<UiNodeIR> children;

    public UiNodeIR(
            String elementType,
            String explicitId,
            boolean customComponent,
            boolean slot,
            Map<String, Object> props,
            Map<String, String> eventHandlers,
            String bindTarget,
            Map<String, UiNodeIR> namedChildren,
            List<UiNodeIR> children
    ) {
        this.elementType = elementType;
        this.explicitId = explicitId;
        this.customComponent = customComponent;
        this.slot = slot;
        this.props = Collections.unmodifiableMap(new LinkedHashMap<>(props));
        this.eventHandlers = Collections.unmodifiableMap(new LinkedHashMap<>(eventHandlers));
        this.bindTarget = bindTarget;
        this.namedChildren = Collections.unmodifiableMap(new LinkedHashMap<>(namedChildren));
        this.children = Collections.unmodifiableList(new ArrayList<>(children));
    }

    public static UiNodeIR from(AloftComponentNode node, CompiledObjectsRegister register) {
        if (node == null) return null;
        String type = node.getName();
        boolean isCustom = register != null && register.getComponentObject(type) != null;
        boolean isSlot = "Slot".equals(type) || "PageContent".equals(type);

        String id = node.getHtmlId();
        if (id != null && id.startsWith("#")) id = id.substring(1);

        Map<String, Object> props = new LinkedHashMap<>();
        Map<String, String> events = new LinkedHashMap<>();
        String bind = null;

        for (AloftComponentNode.AloftComponentProperty prop : node.getProperties()) {
            String key = prop.getName();
            V rawVal = prop.getValue();
            if (rawVal instanceof AloftComponentV) {
                continue; // handled via namedChildNodes
            }
            Object unwrapped = unwrapValue(rawVal);
            if (unwrapped == null) continue;
            if ("id".equals(key)) {
                id = String.valueOf(unwrapped).trim();
            } else if ("bind".equals(key)) {
                bind = String.valueOf(unwrapped).trim();
            } else if (EVENT_PROPS.contains(key)) {
                events.put(key, String.valueOf(unwrapped).trim());
            } else {
                props.put(key, unwrapped);
            }
        }

        Map<String, UiNodeIR> named = new LinkedHashMap<>();
        for (Map.Entry<String, AloftComponentNode> e : node.getNamedChildNodes().entrySet()) {
            UiNodeIR childIr = from(e.getValue(), register);
            if (childIr != null) named.put(e.getKey(), childIr);
        }

        List<UiNodeIR> arrayKids = new ArrayList<>();
        for (AloftComponentNode kid : node.getArrayChildren()) {
            UiNodeIR childIr = from(kid, register);
            if (childIr != null) arrayKids.add(childIr);
        }
        // If there is a single `child` prop and no array children, also expose it cleanly via namedChildren
        return new UiNodeIR(type, id, isCustom, isSlot, props, events, bind, named, arrayKids);
    }

    /**
     * Returns a copy of this layout tree with the first {@code Slot()} replaced by {@code pageContent}
     * (or appended to root's children if no {@code Slot()} exists).
     */
    public UiNodeIR injectIntoSlot(UiNodeIR pageContent) {
        if (pageContent == null) return this;
        if (this.slot) return pageContent;
        boolean[] replaced = { false };
        UiNodeIR updated = replaceSlotRecursive(this, pageContent, replaced);
        if (!replaced[0]) {
            List<UiNodeIR> appended = new ArrayList<>(updated.children);
            appended.add(pageContent);
            return new UiNodeIR(updated.elementType, updated.explicitId, updated.customComponent, updated.slot,
                    updated.props, updated.eventHandlers, updated.bindTarget, updated.namedChildren, appended);
        }
        return updated;
    }

    private static UiNodeIR replaceSlotRecursive(UiNodeIR node, UiNodeIR replacement, boolean[] replaced) {
        if (node.slot && !replaced[0]) {
            replaced[0] = true;
            return replacement;
        }
        Map<String, UiNodeIR> newNamed = new LinkedHashMap<>();
        for (Map.Entry<String, UiNodeIR> e : node.namedChildren.entrySet()) {
            newNamed.put(e.getKey(), replaced[0] ? e.getValue() : replaceSlotRecursive(e.getValue(), replacement, replaced));
        }
        List<UiNodeIR> newKids = new ArrayList<>();
        for (UiNodeIR k : node.children) {
            newKids.add(replaced[0] ? k : replaceSlotRecursive(k, replacement, replaced));
        }
        return new UiNodeIR(node.elementType, node.explicitId, node.customComponent, node.slot,
                node.props, node.eventHandlers, node.bindTarget, newNamed, newKids);
    }

    private static Object unwrapValue(Object raw) {
        while (raw instanceof V v) {
            if (v instanceof NullV || v instanceof UndefinedV) return null;
            raw = v.get();
        }
        if (raw instanceof Object[] arr) {
            List<Object> list = new ArrayList<>();
            for (Object item : arr) {
                Object u = unwrapValue(item);
                if (u != null) list.add(u);
            }
            return list;
        }
        if (raw instanceof Collection<?> col) {
            List<Object> list = new ArrayList<>();
            for (Object item : col) {
                Object u = unwrapValue(item);
                if (u != null) list.add(u);
            }
            return list;
        }
        return raw;
    }

    public String getElementType() { return elementType; }
    public String getExplicitId() { return explicitId; }
    public boolean isCustomComponent() { return customComponent; }
    public boolean isSlot() { return slot; }
    public Map<String, Object> getProps() { return props; }
    public Map<String, String> getEventHandlers() { return eventHandlers; }
    public String getBindTarget() { return bindTarget; }
    public Map<String, UiNodeIR> getNamedChildren() { return namedChildren; }
    public List<UiNodeIR> getChildren() { return children; }

    public String propString(String key, String fallback) {
        Object v = props.get(key);
        return v == null ? fallback : String.valueOf(v);
    }

    public boolean propBool(String key, boolean fallback) {
        Object v = props.get(key);
        if (v instanceof Boolean b) return b;
        if (v == null) return fallback;
        String s = String.valueOf(v).trim().toLowerCase();
        if ("true".equals(s)) return true;
        if ("false".equals(s)) return false;
        return fallback;
    }
}
