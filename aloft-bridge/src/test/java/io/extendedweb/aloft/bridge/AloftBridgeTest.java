package io.extendedweb.aloft.bridge;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class AloftBridgeTest {

    @Test
    void domRefSupportsHtmlParityClassListInlineStyleAndSelectableText() {
        AloftDomRegistry dom = new AloftDomRegistry();
        AloftElementRef alert = dom.register("login-alert", "div");

        assertTrue(alert.isTextSelectable(), "Standard content elements should be selectable by default");
        alert.setClassName("alert alert-error hidden");
        assertTrue(alert.isHidden());
        assertTrue(alert.classList().contains("alert-error"));

        alert.classList().remove("hidden");
        assertFalse(alert.isHidden());
        alert.classList().add("select-none");
        assertFalse(alert.isTextSelectable(), "select-none should disable text selection");

        alert.style().setProperty("background-color", "#123456");
        assertEquals("#123456", alert.style().getPropertyValue("background-color"));

        Map<String, Map<String, Object>> patch = new LinkedHashMap<>();
        patch.put("login-alert", Map.of("textContent", "Welcome back!", "className", "alert alert-success"));
        dom.applyDomPatch(patch);

        assertEquals("Welcome back!", alert.getTextContent());
        assertEquals("alert alert-success", alert.getClassName());
        assertTrue(alert.isTextSelectable());
        assertFalse(alert.isHidden());
    }

    @Test
    void styleResolverResolvesDaisyUiAndLightDarkThemeTokens() {
        AloftThemeTokens theme = new AloftThemeTokens();
        AloftStyleResolver resolver = new AloftStyleResolver(theme);

        AloftComputedStyle btn = resolver.resolve("btn btn-primary btn-lg w-full");
        assertEquals("#2563eb", btn.backgroundColor);
        assertEquals("#ffffff", btn.textColor);
        assertTrue(btn.fullWidth);
        assertFalse(btn.textSelectable);
        assertEquals(8, btn.cornerRadiusDp);

        AloftComputedStyle cardLight = resolver.resolve("card card-border p-4");
        assertEquals("#ffffff", cardLight.backgroundColor);
        assertEquals(16, cardLight.paddingTopDp);
        assertTrue(cardLight.textSelectable);

        theme.setMode("dark");
        AloftComputedStyle cardDark = resolver.resolve("card card-border p-4");
        assertEquals("#0f172a", cardDark.backgroundColor);
        assertEquals("#f1f5f9", cardDark.textColor);
    }

    @Test
    void reactiveStateAndJsonRoundTripWorkCleanly() {
        AloftReactiveState state = new AloftReactiveState();
        AtomicBoolean notified = new AtomicBoolean(false);
        state.subscribe((k, v) -> { if ("status".equals(k) && "signed-in".equals(v)) notified.set(true); });
        state.set("status", "signed-in");
        assertTrue(notified.get());

        String json = AloftJson.stringify(Map.of("ok", true, "state", state.toStateMap(), "count", 3));
        @SuppressWarnings("unchecked")
        Map<String, Object> parsed = (Map<String, Object>) AloftJson.parse(json);
        assertEquals(Boolean.TRUE, parsed.get("ok"));
        assertEquals(3L, parsed.get("count"));
    }
}
