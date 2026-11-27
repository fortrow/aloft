package io.extendedweb.aloft.lib.modules;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a public Java method on an {@link AloftModuleClass} as directly callable from {@code .aloft} source code.
 *
 * <pre>{@code
 * public class BluetoothClass extends AloftModuleClass {
 *     @Override public String getName() { return "Bluetooth"; }
 *
 *     @AloftExport("scan")
 *     public List<Map<String, Object>> scanDevices(int timeoutMs) { ... }
 * }
 * }</pre>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface AloftExport {

    /**
     * Optional method name exposed to {@code .aloft}. Defaults to the Java method name.
     */
    String value() default "";

    /**
     * Short human-readable summary used by A.IDE autocomplete / LSP hover docs.
     */
    String description() default "";

    /**
     * Whether this method can be called without an instance (e.g., {@code Bluetooth.scan(5000)}).
     */
    boolean isStatic() default true;
}
