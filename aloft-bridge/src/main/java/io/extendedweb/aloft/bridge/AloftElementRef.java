package io.extendedweb.aloft.bridge;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Full HTML-DOM-parity reference handle for an Aloft element ({@code #id}).
 * Mirrors browser DOM properties, {@code classList}, inline {@code style}, attributes,
 * selectable text behavior, and event listeners identically across Desktop Java and Android Java.
 */
public final class AloftElementRef {

    public interface NativeBinding {
        void onPropertyChanged(String property, Object newValue);
        default void onAction(String action) { }
    }

    public final class ClassList {
        public void add(String... tokens) {
            if (tokens == null) return;
            Set<String> set = tokenize(className);
            boolean changed = false;
            for (String t : tokens) {
                if (t != null && !t.isBlank()) {
                    for (String part : t.trim().split("\\s+")) {
                        if (set.add(part)) changed = true;
                    }
                }
            }
            if (changed) setClassName(String.join(" ", set));
        }

        public void remove(String... tokens) {
            if (tokens == null) return;
            Set<String> set = tokenize(className);
            boolean changed = false;
            for (String t : tokens) {
                if (t != null && !t.isBlank()) {
                    for (String part : t.trim().split("\\s+")) {
                        if (set.remove(part)) changed = true;
                    }
                }
            }
            if (changed) setClassName(String.join(" ", set));
        }

        public boolean toggle(String token) {
            if (token == null || token.isBlank()) return false;
            Set<String> set = tokenize(className);
            boolean present;
            if (set.contains(token.trim())) {
                set.remove(token.trim());
                present = false;
            } else {
                set.add(token.trim());
                present = true;
            }
            setClassName(String.join(" ", set));
            return present;
        }

        public boolean contains(String token) {
            return token != null && tokenize(className).contains(token.trim());
        }
    }

    public final class InlineStyle {
        public void setProperty(String name, String value) {
            if (name == null || name.isBlank()) return;
            String key = name.trim().toLowerCase();
            if (value == null || value.isBlank()) {
                inlineStyles.remove(key);
            } else {
                inlineStyles.put(key, value.trim());
            }
            notifyChange("style", Collections.unmodifiableMap(inlineStyles));
        }

        public String getPropertyValue(String name) {
            return name == null ? "" : inlineStyles.getOrDefault(name.trim().toLowerCase(), "");
        }

        public void removeProperty(String name) {
            if (name != null && inlineStyles.remove(name.trim().toLowerCase()) != null) {
                notifyChange("style", Collections.unmodifiableMap(inlineStyles));
            }
        }

        public Map<String, String> all() {
            return Collections.unmodifiableMap(inlineStyles);
        }
    }

    private final String id;
    private final String tagName;
    private String value = "";
    private boolean checked = false;
    private String textContent = "";
    private String className = "";
    private boolean hidden = false;
    private boolean disabled = false;
    private boolean textSelectable = true;
    private final Map<String, String> inlineStyles = new LinkedHashMap<>();
    private final Map<String, String> attributes = new LinkedHashMap<>();
    private final Map<String, List<Consumer<AloftElementRef>>> eventListeners = new LinkedHashMap<>();
    private final List<NativeBinding> bindings = new ArrayList<>();
    private final ClassList classList = new ClassList();
    private final InlineStyle inlineStyle = new InlineStyle();

    public AloftElementRef(String id, String tagName) {
        this.id = id != null ? id : "";
        this.tagName = tagName != null ? tagName : "div";
    }

    public String getId() { return id; }
    public String getTagName() { return tagName; }

    public String getValue() { return value; }
    public void setValue(String value) {
        String next = value == null ? "" : value;
        if (!next.equals(this.value)) {
            this.value = next;
            notifyChange("value", next);
        }
    }

    public boolean isChecked() { return checked; }
    public void setChecked(boolean checked) {
        if (this.checked != checked) {
            this.checked = checked;
            notifyChange("checked", checked);
        }
    }

    public String getTextContent() { return textContent; }
    public void setTextContent(String textContent) {
        String next = textContent == null ? "" : textContent;
        if (!next.equals(this.textContent)) {
            this.textContent = next;
            notifyChange("textContent", next);
        }
    }

    public String getInnerText() { return getTextContent(); }
    public void setInnerText(String innerText) { setTextContent(innerText); }

    public String getClassName() { return className; }
    public void setClassName(String className) {
        String next = className == null ? "" : className.trim();
        this.className = next;
        Set<String> tokens = tokenize(next);
        this.hidden = tokens.contains("hidden");
        this.textSelectable = !tokens.contains("select-none");
        notifyChange("className", next);
    }

    public ClassList classList() { return classList; }
    public InlineStyle style() { return inlineStyle; }

    public boolean isHidden() { return hidden; }
    public void setHidden(boolean hidden) {
        this.hidden = hidden;
        if (hidden) classList.add("hidden"); else classList.remove("hidden");
        notifyChange("hidden", hidden);
    }

    public boolean isDisabled() { return disabled; }
    public void setDisabled(boolean disabled) {
        this.disabled = disabled;
        notifyChange("disabled", disabled);
    }

    public boolean isTextSelectable() { return textSelectable; }
    public void setTextSelectable(boolean selectable) {
        this.textSelectable = selectable;
        notifyChange("textSelectable", selectable);
    }

    public String getAttribute(String key) {
        return key == null ? null : attributes.get(key);
    }

    public void setAttribute(String key, String value) {
        if (key == null) return;
        attributes.put(key, value == null ? "" : value);
        notifyChange("attr:" + key, value);
    }

    public void removeAttribute(String key) {
        if (key != null && attributes.remove(key) != null) {
            notifyChange("attr:" + key, null);
        }
    }

    public void focus() { notifyAction("focus"); }
    public void blur() { notifyAction("blur"); }
    public void click() { dispatchEvent("click"); notifyAction("click"); }
    public void clear() { setValue(""); setTextContent(""); }
    public void scrollIntoView() { notifyAction("scrollIntoView"); }

    public void addEventListener(String event, Consumer<AloftElementRef> listener) {
        if (event == null || listener == null) return;
        eventListeners.computeIfAbsent(event.toLowerCase(), k -> new ArrayList<>()).add(listener);
    }

    public void dispatchEvent(String event) {
        if (event == null) return;
        List<Consumer<AloftElementRef>> list = eventListeners.get(event.toLowerCase());
        if (list != null) {
            for (Consumer<AloftElementRef> fn : new ArrayList<>(list)) {
                fn.accept(this);
            }
        }
    }

    public void bind(NativeBinding binding) {
        if (binding != null && !bindings.contains(binding)) {
            bindings.add(binding);
        }
    }

    public Map<String, Object> toSnapshot() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("value", value);
        m.put("textContent", textContent);
        m.put("className", className);
        m.put("hidden", hidden);
        m.put("disabled", disabled);
        m.put("checked", checked);
        return m;
    }

    public void applyPatch(Map<String, Object> patch) {
        if (patch == null) return;
        if (patch.containsKey("value")) setValue(patch.get("value") == null ? "" : String.valueOf(patch.get("value")));
        if (patch.containsKey("textContent")) setTextContent(patch.get("textContent") == null ? "" : String.valueOf(patch.get("textContent")));
        if (patch.containsKey("innerText")) setTextContent(patch.get("innerText") == null ? "" : String.valueOf(patch.get("innerText")));
        if (patch.containsKey("className")) setClassName(patch.get("className") == null ? "" : String.valueOf(patch.get("className")));
        if (patch.containsKey("hidden") && patch.get("hidden") instanceof Boolean b) setHidden(b);
        if (patch.containsKey("disabled") && patch.get("disabled") instanceof Boolean b) setDisabled(b);
        if (patch.containsKey("checked") && patch.get("checked") instanceof Boolean b) setChecked(b);
    }

    private void notifyChange(String property, Object val) {
        for (NativeBinding b : new ArrayList<>(bindings)) {
            b.onPropertyChanged(property, val);
        }
    }

    private void notifyAction(String action) {
        for (NativeBinding b : new ArrayList<>(bindings)) {
            b.onAction(action);
        }
    }

    private static Set<String> tokenize(String raw) {
        Set<String> out = new LinkedHashSet<>();
        if (raw == null || raw.isBlank()) return out;
        out.addAll(Arrays.asList(raw.trim().split("\\s+")));
        return out;
    }
}
