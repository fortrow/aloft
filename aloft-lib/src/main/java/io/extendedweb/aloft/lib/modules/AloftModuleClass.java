package io.extendedweb.aloft.lib.modules;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.*;

/**
 * Base class for Java-backed classes exposed directly to {@code .aloft} code by an {@link AloftModule}.
 *
 * <p>Module authors can simply annotate public methods with {@link AloftExport} (and optionally override
 * {@link #getName()}). Aloft automatically discovers exported methods, exposes their signatures to the
 * compiler and A.IDE LSP, and invokes them with type coercion at runtime.
 */
public abstract class AloftModuleClass {

    private Map<String, Method> exportedMethods;

    /**
     * The class name visible in {@code .aloft} code (e.g., {@code "Bluetooth"}, {@code "Camera"}, {@code "Stripe"}).
     * Defaults to the simple Java class name.
     */
    public String getName() {
        return getClass().getSimpleName();
    }

    /**
     * Optional namespace / package prefix (e.g., {@code "hardware"} for {@code hardware.Bluetooth}).
     */
    public String getNamespace() {
        return "";
    }

    /**
     * Returns metadata for all {@link AloftExport}-annotated methods on this class.
     */
    public Map<String, ExportedMethodInfo> getExportedMethods() {
        ensureDiscovered();
        Map<String, ExportedMethodInfo> info = new LinkedHashMap<>();
        for (Map.Entry<String, Method> entry : exportedMethods.entrySet()) {
            Method m = entry.getValue();
            AloftExport ann = m.getAnnotation(AloftExport.class);
            List<String> paramTypes = new ArrayList<>();
            for (Parameter p : m.getParameters()) {
                paramTypes.add(p.getType().getSimpleName());
            }
            info.put(entry.getKey(), new ExportedMethodInfo(
                    entry.getKey(),
                    ann != null ? ann.description() : "",
                    ann == null || ann.isStatic(),
                    m.getReturnType().getSimpleName(),
                    Collections.unmodifiableList(paramTypes)
            ));
        }
        return Collections.unmodifiableMap(info);
    }

    /**
     * Invokes an exported method by name from {@code .aloft} code. Subclasses may override this for
     * fully dynamic dispatch; the default implementation resolves {@link AloftExport} methods via reflection.
     */
    public Object invoke(String methodName, Object... args) throws Exception {
        ensureDiscovered();
        Method target = exportedMethods.get(methodName);
        if (target == null) {
            throw new NoSuchMethodException(getName() + "." + methodName + " is not exported");
        }
        Object[] safeArgs = args == null ? new Object[0] : args;
        Object[] coerced = coerceArgs(target.getParameterTypes(), safeArgs);
        try {
            return target.invoke(this, coerced);
        } catch (InvocationTargetException ite) {
            Throwable cause = ite.getCause();
            if (cause instanceof Exception ex) throw ex;
            if (cause instanceof Error err) throw err;
            throw ite;
        }
    }

    private void ensureDiscovered() {
        if (exportedMethods != null) return;
        Map<String, Method> discovered = new LinkedHashMap<>();
        for (Method m : getClass().getMethods()) {
            AloftExport ann = m.getAnnotation(AloftExport.class);
            if (ann == null) continue;
            String exportName = ann.value().isBlank() ? m.getName() : ann.value().trim();
            m.setAccessible(true);
            discovered.put(exportName, m);
        }
        exportedMethods = discovered;
    }

    private static Object[] coerceArgs(Class<?>[] paramTypes, Object[] rawArgs) {
        if (paramTypes.length == 0) return new Object[0];
        // Varargs or single Object[] catch-all
        if (paramTypes.length == 1 && paramTypes[0] == Object[].class) {
            return new Object[]{rawArgs};
        }
        Object[] out = new Object[paramTypes.length];
        for (int i = 0; i < paramTypes.length; i++) {
            Object val = i < rawArgs.length ? rawArgs[i] : null;
            out[i] = coerceSingle(paramTypes[i], val);
        }
        return out;
    }

    private static Object coerceSingle(Class<?> target, Object val) {
        if (val == null) {
            if (!target.isPrimitive()) return null;
            if (target == boolean.class) return false;
            if (target == int.class) return 0;
            if (target == long.class) return 0L;
            if (target == double.class) return 0.0;
            if (target == float.class) return 0.0f;
            return 0;
        }
        if (target.isInstance(val)) return val;
        if (target == String.class) return val.toString();
        if (target == int.class || target == Integer.class) {
            if (val instanceof Number n) return n.intValue();
            return Integer.parseInt(val.toString().trim());
        }
        if (target == long.class || target == Long.class) {
            if (val instanceof Number n) return n.longValue();
            return Long.parseLong(val.toString().trim());
        }
        if (target == double.class || target == Double.class) {
            if (val instanceof Number n) return n.doubleValue();
            return Double.parseDouble(val.toString().trim());
        }
        if (target == boolean.class || target == Boolean.class) {
            if (val instanceof Boolean b) return b;
            return Boolean.parseBoolean(val.toString().trim());
        }
        return val;
    }

    public record ExportedMethodInfo(
            String name,
            String description,
            boolean isStatic,
            String returnType,
            List<String> parameterTypes
    ) {}
}
