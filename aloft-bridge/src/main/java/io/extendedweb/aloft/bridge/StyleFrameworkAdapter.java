package io.extendedweb.aloft.bridge;

/**
 * Pluggable CSS-framework adapter allowing any CSS framework (DaisyUI/Tailwind, Bootstrap,
 * Bulma, or custom StyleModules) to resolve its class tokens into native {@link AloftComputedStyle} values.
 */
public interface StyleFrameworkAdapter {
    String frameworkName();
    boolean applyToken(String token, AloftThemeTokens theme, AloftComputedStyle style);
}
