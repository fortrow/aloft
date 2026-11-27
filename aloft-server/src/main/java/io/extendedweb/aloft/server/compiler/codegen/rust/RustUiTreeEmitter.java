package io.extendedweb.aloft.server.compiler.codegen.rust;

import io.extendedweb.aloft.server.compiler.compile.base.AloftFunctionContainer;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftVariable;
import io.extendedweb.aloft.server.compiler.ir.AloftAppIR;
import io.extendedweb.aloft.server.compiler.ir.UiNodeIR;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Unified Rust UI component & page screen generator targeting {@code aloft_runtime::UiNode}.
 * The exact same generated Rust modules power Windows, Linux, macOS, Android, and iOS.
 */
public final class RustUiTreeEmitter {

    private RustUiTreeEmitter() { }

    public static String emitComponentModule(AloftAppIR ir, AloftAppIR.ComponentIR comp) {
        StringBuilder sb = new StringBuilder();
        sb.append("#![allow(dead_code, unused_variables, unused_mut, non_snake_case)]\n\n");
        sb.append("use aloft_runtime::{ui_el, AloftRt, AloftSceneContext, AloftVal, EventCallback, UiNode};\n");
        sb.append("use serde_json::{json, Value};\n");
        sb.append("use std::rc::Rc;\n\n");

        Set<String> stateVars = new LinkedHashSet<>();
        for (AloftVariable v : comp.getDeclaredVars()) stateVars.add(v.getIdentifier());

        for (AloftFunctionContainer fn : comp.getFrontendUpdates()) {
            sb.append(RustAstEmitter.emitFrontendUpdateFn(fn, stateVars)).append("\n");
        }
        for (AloftFunctionContainer fn : comp.getBackendUpdates()) {
            sb.append(RustAstEmitter.emitBackendUpdateStub(comp.getName(), fn)).append("\n");
        }

        sb.append("pub fn build(ctx: &AloftSceneContext) -> UiNode {\n");
        if (comp.getRootNode() != null) {
            sb.append("    ").append(emitNodeExpr(comp.getRootNode(), comp, "    ")).append("\n");
        } else {
            sb.append("    ui_el(ctx, \"Container\", \"\", &[], vec![], vec![])\n");
        }
        sb.append("}\n");
        return sb.toString();
    }

    public static String emitPageModule(AloftAppIR ir, AloftAppIR.PageIR page) {
        StringBuilder sb = new StringBuilder();
        sb.append("#![allow(dead_code, unused_variables, non_snake_case)]\n\n");
        sb.append("use aloft_runtime::{ui_el, AloftSceneContext, UiNode};\n\n");
        sb.append("pub const TITLE: &str = ").append(RustAstEmitter.quote(page.getTitle())).append(";\n\n");
        sb.append("pub fn build(ctx: &AloftSceneContext) -> UiNode {\n");
        UiNodeIR root = page.getWrappedNode();
        if (root != null) {
            sb.append("    ").append(emitNodeExpr(root, null, "    ")).append("\n");
        } else {
            sb.append("    ui_el(ctx, \"Container\", \"\", &[], vec![], vec![])\n");
        }
        sb.append("}\n");
        return sb.toString();
    }

    private static String emitNodeExpr(UiNodeIR node, AloftAppIR.ComponentIR ownerComp, String indent) {
        if (node.isCustomComponent()) {
            return "crate::ui::" + snake(node.getElementType()) + "::build(ctx)";
        }
        String nextIndent = indent + "    ";
        StringBuilder sb = new StringBuilder();
        sb.append("ui_el(ctx, ")
                .append(RustAstEmitter.quote(node.getElementType())).append(", ")
                .append(RustAstEmitter.quote(node.getExplicitId() == null ? "" : node.getExplicitId())).append(", ");

        // Props slice
        sb.append(emitPropsSlice(node.getProps())).append(", ");

        // Events vec
        sb.append(emitEventsVec(node, ownerComp)).append(", ");

        // Children vec
        List<UiNodeIR> allChildren = new ArrayList<>();
        allChildren.addAll(node.getNamedChildren().values());
        allChildren.addAll(node.getChildren());
        if (allChildren.isEmpty()) {
            sb.append("vec![]");
        } else {
            sb.append("vec![\n");
            for (int i = 0; i < allChildren.size(); i++) {
                sb.append(nextIndent).append(emitNodeExpr(allChildren.get(i), ownerComp, nextIndent)).append(",\n");
            }
            sb.append(indent).append("]");
        }
        sb.append(")");
        return sb.toString();
    }

    private static String emitPropsSlice(Map<String, Object> props) {
        if (props == null || props.isEmpty()) return "&[]";
        List<String> pairs = new ArrayList<>();
        for (Map.Entry<String, Object> e : props.entrySet()) {
            String val = e.getValue() == null ? "" : String.valueOf(e.getValue());
            pairs.add("(" + RustAstEmitter.quote(e.getKey()) + ", " + RustAstEmitter.quote(val) + ")");
        }
        return "&[" + String.join(", ", pairs) + "]";
    }

    private static String emitEventsVec(UiNodeIR node, AloftAppIR.ComponentIR ownerComp) {
        Map<String, String> events = node.getEventHandlers();
        if (events == null || events.isEmpty() || ownerComp == null) return "vec![]";

        Map<String, Integer> fnArity = new LinkedHashMap<>();
        for (AloftFunctionContainer fn : ownerComp.getFrontendUpdates()) fnArity.put(fn.getName(), fn.getArgs().size());
        for (AloftFunctionContainer fn : ownerComp.getBackendUpdates()) fnArity.put(fn.getName(), fn.getArgs().size());

        String nodeId = node.getExplicitId() == null ? "" : node.getExplicitId();
        List<String> entries = new ArrayList<>();
        for (Map.Entry<String, String> e : events.entrySet()) {
            String targetFn = e.getValue();
            if (targetFn != null && targetFn.contains("(")) targetFn = targetFn.substring(0, targetFn.indexOf('(')).trim();
            if (targetFn != null && fnArity.containsKey(targetFn)) {
                int arity = fnArity.get(targetFn);
                List<String> callArgs = new ArrayList<>();
                callArgs.add("&c");
                for (int i = 0; i < arity; i++) {
                    if (i == 0 && !nodeId.isBlank()) {
                        callArgs.add("json!(c.dom.get(" + RustAstEmitter.quote(nodeId) + ").borrow().value().to_string())");
                    } else {
                        callArgs.add("Value::Null");
                    }
                }
                entries.add("(" + RustAstEmitter.quote(e.getKey()) + ", { let c = ctx.clone(); Rc::new(move || " + targetFn + "(" + String.join(", ", callArgs) + ")) as EventCallback })");
            }
        }
        if (entries.isEmpty()) return "vec![]";
        return "vec![" + String.join(", ", entries) + "]";
    }

    public static String snake(String name) {
        if (name == null || name.isBlank()) return "mod_item";
        String s = name.replaceAll("([a-z0-9])([A-Z])", "$1_$2")
                .replaceAll("[^a-zA-Z0-9_]+", "_")
                .toLowerCase(Locale.ROOT);
        if (s.equals("type") || s.equals("match") || s.equals("mod") || s.equals("self") || s.equals("main")) {
            return s + "_mod";
        }
        return s;
    }
}
