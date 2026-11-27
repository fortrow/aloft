package io.extendedweb.aloft.bridge;

import java.util.List;
import java.util.Map;

/**
 * Platform renderer interface implemented by the unified {@code AloftCanvasRenderer}
 * (shared across Desktop Skia/GLFW and Android Canvas/Skia) as well as any custom target renderer.
 *
 * @param <V> scene node or native view base type ({@code AloftCanvasNode} on Desktop and Android)
 */
public interface AloftNativeRenderer<V> {

    AloftStyleResolver styleResolver();

    AloftDomRegistry dom();

    AloftReactiveState state();

    V element(String elementType, String id, Map<String, Object> props, Map<String, Runnable> events, List<V> children);

    void applyComputedStyle(V view, AloftComputedStyle style);
}
