package io.extendedweb.aloft.bridge;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Compact runtime helper used by AOT-compiled Java code (Backend, Desktop, Android)
 * to execute Aloft's dynamic operators, truthiness, string/collection methods, and object literals cleanly.
 */
public final class AloftRt {

    private AloftRt() { }

    public static boolean truthy(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.doubleValue() != 0.0;
        if (v instanceof String s) return !s.isEmpty() && !"false".equalsIgnoreCase(s);
        if (v instanceof Collection<?> c) return !c.isEmpty();
        if (v instanceof Map<?, ?> m) return !m.isEmpty();
        return true;
    }

    public static boolean eq(Object a, Object b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        if (a instanceof Number na && b instanceof Number nb) {
            return Double.compare(na.doubleValue(), nb.doubleValue()) == 0;
        }
        return Objects.equals(String.valueOf(a), String.valueOf(b));
    }

    public static boolean neq(Object a, Object b) {
        return !eq(a, b);
    }

    public static Object add(Object a, Object b) {
        if (a instanceof String || b instanceof String) {
            return (a == null ? "" : String.valueOf(a)) + (b == null ? "" : String.valueOf(b));
        }
        if (a instanceof Number na && b instanceof Number nb) {
            if (na instanceof Double || nb instanceof Double || na instanceof Float || nb instanceof Float) {
                return na.doubleValue() + nb.doubleValue();
            }
            return na.longValue() + nb.longValue();
        }
        return str(a) + str(b);
    }

    public static double sub(Object a, Object b) { return num(a) - num(b); }
    public static double mul(Object a, Object b) { return num(a) * num(b); }
    public static double div(Object a, Object b) { double d = num(b); return d == 0.0 ? 0.0 : num(a) / d; }
    public static double mod(Object a, Object b) { double d = num(b); return d == 0.0 ? 0.0 : num(a) % d; }
    public static boolean lt(Object a, Object b) { return num(a) < num(b); }
    public static boolean lte(Object a, Object b) { return num(a) <= num(b); }
    public static boolean gt(Object a, Object b) { return num(a) > num(b); }
    public static boolean gte(Object a, Object b) { return num(a) >= num(b); }

    public static double num(Object v) {
        if (v instanceof Number n) return n.doubleValue();
        if (v == null) return 0.0;
        try { return Double.parseDouble(String.valueOf(v).trim()); } catch (NumberFormatException ignored) { return 0.0; }
    }

    public static String str(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    public static String trim(Object v) { return str(v).trim(); }
    public static String lower(Object v) { return str(v).toLowerCase(Locale.ROOT); }
    public static String upper(Object v) { return str(v).toUpperCase(Locale.ROOT); }

    public static boolean contains(Object target, Object needle) {
        if (target == null || needle == null) return false;
        if (target instanceof String s) return s.contains(str(needle));
        if (target instanceof Collection<?> c) return c.contains(needle);
        if (target instanceof Map<?, ?> m) return m.containsKey(needle);
        return str(target).contains(str(needle));
    }

    public static int len(Object v) {
        if (v == null) return 0;
        if (v instanceof String s) return s.length();
        if (v instanceof Collection<?> c) return c.size();
        if (v instanceof Map<?, ?> m) return m.size();
        if (v instanceof Object[] a) return a.length;
        return str(v).length();
    }

    public static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (kv == null) return map;
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return map;
    }

    public static List<Object> listOf(Object... items) {
        return items == null ? new ArrayList<>() : new ArrayList<>(Arrays.asList(items));
    }

    public static Object prop(Object target, String name) {
        if (target == null || name == null) return null;
        if ("length".equals(name) || "size".equals(name)) return len(target);
        if (target instanceof Map<?, ?> m) return m.get(name);
        if (target instanceof AloftElementRef el) {
            return switch (name) {
                case "value" -> el.getValue();
                case "textContent", "innerText" -> el.getTextContent();
                case "className" -> el.getClassName();
                case "hidden" -> el.isHidden();
                case "disabled" -> el.isDisabled();
                case "checked" -> el.isChecked();
                default -> el.getAttribute(name);
            };
        }
        try {
            Method get = target.getClass().getMethod("get", String.class);
            return get.invoke(target, name);
        } catch (Exception ignored) { }
        try {
            Field f = target.getClass().getField(name);
            return f.get(target);
        } catch (Exception ignored) { }
        try {
            String getter = "get" + Character.toUpperCase(name.charAt(0)) + name.substring(1);
            Method m = target.getClass().getMethod(getter);
            return m.invoke(target);
        } catch (Exception ignored) { }
        return null;
    }

    @SuppressWarnings("unchecked")
    public static void setProp(Object target, String name, Object value) {
        if (target == null || name == null) return;
        if (target instanceof Map<?, ?> m) {
            ((Map<String, Object>) m).put(name, value);
            return;
        }
        if (target instanceof AloftElementRef el) {
            switch (name) {
                case "value" -> el.setValue(str(value));
                case "textContent", "innerText" -> el.setTextContent(str(value));
                case "className" -> el.setClassName(str(value));
                case "hidden" -> el.setHidden(truthy(value));
                case "disabled" -> el.setDisabled(truthy(value));
                case "checked" -> el.setChecked(truthy(value));
                default -> el.setAttribute(name, str(value));
            }
            return;
        }
        try {
            Field f = target.getClass().getField(name);
            f.set(target, value);
        } catch (Exception ignored) { }
    }

    public static Object invoke(Object target, String methodName, Object... args) {
        if (target == null || methodName == null) return null;
        int argc = args == null ? 0 : args.length;
        try {
            for (Method m : target.getClass().getMethods()) {
                if (m.getName().equals(methodName) && m.getParameterCount() == argc) {
                    return m.invoke(target, args);
                }
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to invoke " + methodName + " on " + target.getClass().getSimpleName(), e);
        }
        return null;
    }
}
