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

    // =========================================================================
    // Native Math Library (1:1 parity across Java, JS, and Rust)
    // =========================================================================

    public static final double PI = Math.PI;
    public static final double E = Math.E;
    public static final double TAU = Math.PI * 2.0;

    public static double mathAbs(Object x) { return Math.abs(num(x)); }
    public static double mathFloor(Object x) { return Math.floor(num(x)); }
    public static double mathCeil(Object x) { return Math.ceil(num(x)); }
    public static long mathRound(Object x) { return Math.round(num(x)); }
    public static double mathTrunc(Object x) { double d = num(x); return d < 0 ? Math.ceil(d) : Math.floor(d); }
    public static double mathSign(Object x) { return Math.signum(num(x)); }
    public static double mathMin(Object a, Object b) { return Math.min(num(a), num(b)); }
    public static double mathMax(Object a, Object b) { return Math.max(num(a), num(b)); }
    public static double mathClamp(Object x, Object lo, Object hi) { return Math.min(Math.max(num(x), num(lo)), num(hi)); }
    public static double mathPow(Object base, Object exp) { return Math.pow(num(base), num(exp)); }
    public static double mathSqrt(Object x) { return Math.sqrt(num(x)); }
    public static double mathCbrt(Object x) { return Math.cbrt(num(x)); }
    public static double mathHypot(Object a, Object b) { return Math.hypot(num(a), num(b)); }
    public static double mathSin(Object x) { return Math.sin(num(x)); }
    public static double mathCos(Object x) { return Math.cos(num(x)); }
    public static double mathTan(Object x) { return Math.tan(num(x)); }
    public static double mathAsin(Object x) { return Math.asin(num(x)); }
    public static double mathAcos(Object x) { return Math.acos(num(x)); }
    public static double mathAtan(Object x) { return Math.atan(num(x)); }
    public static double mathAtan2(Object y, Object x) { return Math.atan2(num(y), num(x)); }
    public static double mathLog(Object x) { return Math.log(num(x)); }
    public static double mathLog10(Object x) { return Math.log10(num(x)); }
    public static double mathLog2(Object x) { return Math.log(num(x)) / Math.log(2.0); }
    public static double mathExp(Object x) { return Math.exp(num(x)); }
    public static double mathRandom() { return java.util.concurrent.ThreadLocalRandom.current().nextDouble(); }
    public static long mathRandomInt(Object min, Object max) {
        long lo = (long) Math.floor(num(min));
        long hi = (long) Math.floor(num(max));
        if (hi <= lo) return lo;
        return java.util.concurrent.ThreadLocalRandom.current().nextLong(lo, hi + 1);
    }
    public static double mathLerp(Object a, Object b, Object t) {
        double av = num(a), bv = num(b), tv = num(t);
        return av + (bv - av) * tv;
    }
    public static double mathToRadians(Object deg) { return Math.toRadians(num(deg)); }
    public static double mathToDegrees(Object rad) { return Math.toDegrees(num(rad)); }

    // =========================================================================
    // Native Parsing, String, Collection, JSON & Time Stdlib
    // =========================================================================

    public static long parseIntVal(Object v) {
        if (v instanceof Number n) return n.longValue();
        try { return Long.parseLong(str(v).trim()); } catch (Exception e) { return (long) num(v); }
    }

    public static double parseFloatVal(Object v) { return num(v); }

    public static String toFixed(Object v, Object digits) {
        int d = Math.max(0, Math.min(20, (int) parseIntVal(digits)));
        return String.format(Locale.ROOT, "%." + d + "f", num(v));
    }

    public static boolean isNaNVal(Object v) {
        if (v instanceof Number n) return Double.isNaN(n.doubleValue());
        try { return Double.isNaN(Double.parseDouble(str(v).trim())); } catch (Exception e) { return true; }
    }

    public static boolean isFiniteVal(Object v) {
        if (v instanceof Number n) return Double.isFinite(n.doubleValue());
        try { return Double.isFinite(Double.parseDouble(str(v).trim())); } catch (Exception e) { return false; }
    }

    public static String replace(Object s, Object from, Object to) {
        return str(s).replace(str(from), str(to));
    }

    public static List<Object> split(Object s, Object delim) {
        String d = str(delim);
        if (d.isEmpty()) {
            List<Object> chars = new ArrayList<>();
            for (char c : str(s).toCharArray()) chars.add(String.valueOf(c));
            return chars;
        }
        return new ArrayList<>(Arrays.asList(str(s).split(java.util.regex.Pattern.quote(d), -1)));
    }

    public static String join(Object list, Object delim) {
        String d = str(delim);
        if (list instanceof Collection<?> c) {
            StringBuilder sb = new StringBuilder();
            boolean first = true;
            for (Object item : c) {
                if (!first) sb.append(d);
                sb.append(str(item));
                first = false;
            }
            return sb.toString();
        }
        return str(list);
    }

    public static boolean startsWith(Object s, Object prefix) { return str(s).startsWith(str(prefix)); }
    public static boolean endsWith(Object s, Object suffix) { return str(s).endsWith(str(suffix)); }
    public static int indexOf(Object s, Object sub) { return str(s).indexOf(str(sub)); }

    public static String substr(Object s, Object start) {
        String text = str(s);
        int st = Math.max(0, Math.min(text.length(), (int) parseIntVal(start)));
        return text.substring(st);
    }

    public static String substr(Object s, Object start, Object length) {
        String text = str(s);
        int st = Math.max(0, Math.min(text.length(), (int) parseIntVal(start)));
        int len = Math.max(0, (int) parseIntVal(length));
        return text.substring(st, Math.min(text.length(), st + len));
    }

    @SuppressWarnings("unchecked")
    public static List<Object> push(Object arr, Object item) {
        List<Object> list = (arr instanceof List<?> l) ? (List<Object>) l : new ArrayList<>();
        list.add(item);
        return list;
    }

    @SuppressWarnings("unchecked")
    public static Object pop(Object arr) {
        if (arr instanceof List<?> l && !l.isEmpty()) {
            return ((List<Object>) l).remove(l.size() - 1);
        }
        return null;
    }

    public static List<Object> slice(Object arr, Object start, Object end) {
        if (!(arr instanceof List<?> l)) return new ArrayList<>();
        int size = l.size();
        int s = Math.max(0, Math.min(size, (int) parseIntVal(start)));
        int e = end == null ? size : Math.max(s, Math.min(size, (int) parseIntVal(end)));
        return new ArrayList<>(l.subList(s, e));
    }

    public static List<Object> keys(Object obj) {
        if (obj instanceof Map<?, ?> m) return new ArrayList<>(m.keySet());
        return new ArrayList<>();
    }

    public static List<Object> values(Object obj) {
        if (obj instanceof Map<?, ?> m) return new ArrayList<>(m.values());
        return new ArrayList<>();
    }

    public static Map<String, Object> merge(Object a, Object b) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (a instanceof Map<?, ?> ma) ma.forEach((k, v) -> out.put(String.valueOf(k), v));
        if (b instanceof Map<?, ?> mb) mb.forEach((k, v) -> out.put(String.valueOf(k), v));
        return out;
    }

    public static List<Object> range(Object start, Object end) {
        long s = parseIntVal(start);
        long e = parseIntVal(end);
        List<Object> out = new ArrayList<>();
        for (long i = s; i < e && out.size() < 100_000; i++) out.add(i);
        return out;
    }

    public static List<Object> reverse(Object arr) {
        if (!(arr instanceof List<?> l)) return new ArrayList<>();
        List<Object> copy = new ArrayList<>(l);
        java.util.Collections.reverse(copy);
        return copy;
    }

    public static List<Object> sort(Object arr) {
        if (!(arr instanceof List<?> l)) return new ArrayList<>();
        List<Object> copy = new ArrayList<>(l);
        copy.sort((x, y) -> {
            if (x instanceof Number nx && y instanceof Number ny) {
                return Double.compare(nx.doubleValue(), ny.doubleValue());
            }
            return str(x).compareTo(str(y));
        });
        return copy;
    }

    public static String jsonEncode(Object v) { return AloftJson.stringify(v); }
    public static Object jsonDecode(Object s) { return AloftJson.parse(str(s)); }
    public static long now() { return System.currentTimeMillis(); }
    public static String isoNow() { return java.time.Instant.now().toString(); }
    public static Object log(Object v) { System.out.println("[Aloft] " + str(v)); return v; }
}
