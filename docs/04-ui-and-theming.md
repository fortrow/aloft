# 04 — Aloft OS UI Design System & Theming

> **Audience:** Beginner → Advanced. Learn how to build polished interfaces with Aloft's 84 built-in elements, reactive directives, themes, and custom Java `StyleModule` overrides.

---

## Philosophy: Zero CSS Classes in `.aloft`

In Aloft, you never clutter component markup with utility class strings. Instead, you compose **semantic OS UI elements** with clean, portable properties (`variant`, `size`, `gap`, `columns`, `align`, `justify`).

- **Radix Colors v3 / 12-Step OKLCH Scales:** Automatic foreground/background contrast in both Light and Dark modes.
- **Native Desktop & Mobile Ergonomics:** Windows 11 Mica/Acrylic navigation rails, macOS/iOS segmented controls & spring toggles, and crisp accessible web controls from the exact same `.aloft` code.
- **Swappable Styling:** Every element's HTML/CSS mapping lives in Java's `StyleModule` (`DefaultModule`), so enterprises can completely re-skin an entire application without touching a single `.aloft` component.

---

## Semantic Variants & Size Scales

Most controls accept `variant` and `size`:

| Property | Supported Tokens |
| --- | --- |
| `variant` | `"primary"`, `"secondary"`, `"soft primary"`, `"soft secondary"`, `"surface"`, `"outline"`, `"ghost"`, `"success"`, `"warning"`, `"error"`, `"muted"`, `"page"` |
| `size` | `"xs"`, `"sm"`, `"md"`, `"lg"` |
| `gap` | `"xs"`, `"sm"`, `"md"`, `"lg"`, `"xl"` |
| `align` | `"start"`, `"center"`, `"end"`, `"stretch"` |
| `justify` | `"start"`, `"center"`, `"between"`, `"end"` |

---

## Built-In Element Catalog (84 Elements)

### Navigation & App Shell
| Element | Key Properties | Description |
| --- | --- | --- |
| `NavBar` / `Navbar` | `brand`, `brandHref`, `sticky`, `badge`, `center`, `end` | Sticky Acrylic top navigation bar |
| `NavigationView` | `title`, `items`, `active`, `children` | Win11 Mica sidebar navigation rail + main content shell |
| `TitleBar` | `title`, `subtitle` | Desktop OS window titlebar |
| `CommandBar` | `children` | Win11 Acrylic action toolbar |
| `Tabs` | `tabs`, `active`, `children` | Switchable multi-panel tab container |
| `TabBar` | `items`, `active` | iOS-style bottom navigation bar |
| `BreadcrumbBar` | `items` | Hierarchical breadcrumb trail |
| `Link` | `text`, `href`, `variant` | SPA client-side navigation link |
| `Drawer` / `Sidebar` | `open`, `side`, `children` | Slide-over panel / side rail |
| `PipsPager` | `count`, `active` | Win11 dot page indicator |

### Layout & Containers
| Element | Key Properties | Description |
| --- | --- | --- |
| `Container` | `variant`, `children` | Centered max-width or full-page container |
| `Row` | `gap`, `wrap`, `align`, `justify`, `id`, `children` | Horizontal Flexbox row |
| `Column` | `gap`, `align`, `justify`, `id`, `children` | Vertical Flexbox column |
| `Grid` | `columns` (`"1"`–`"4"`), `gap`, `children` | Responsive CSS/Taffy grid |
| `Card` | `badge`, `badgeVariant`, `title`, `text`, `children` | Elevated surface card |
| `Form` | `title`, `description`, `inset`, `children` | Inset-grouped settings & form container |
| `Separator` | — | Subtle hairline divider |
| `Spacer` | — | Flexible layout spacer |
| `ScrollArea` | `height`, `children` | Scrollable viewport container |

### Inputs & Forms
| Element | Key Properties | Description |
| --- | --- | --- |
| `TextBox` / `InputBox` / `Input` | `id`, `label`, `placeholder`, `value`, `type`, `helpText`, `required` | Single-line text/email/password/search input |
| `TextArea` | `id`, `label`, `placeholder`, `value`, `rows` | Multi-line text field |
| `RichTextArea` | `id`, `label`, `placeholder`, `value`, `helpText` | Rich formatted editor with live toolbar |
| `AutoSuggestBox` | `placeholder`, `suggestions`, `shortcut` | Search box with `Ctrl+K` shortcut & live suggestions |
| `DatePicker` | `label`, `value`, `mode` (`date`/`time`/`datetime`), `min`, `max` | Popover calendar date/time picker |
| `ColorPicker` | `label`, `value`, `swatches` | Swatch & color value picker |
| `NumberBox` | `label`, `value`, `min`, `max`, `step` | Numeric stepper input |
| `Select` / `ComboBox` | `label`, `options`, `value` | Dropdown single-select input |
| `Checkbox` | `id`, `label`, `checked` | Radix-accented checkbox |
| `Switch` | `id`, `label`, `checked` | iOS/Win11 spring toggle switch |
| `RadioGroup` | `label`, `options`, `value` | Mutually exclusive radio selection |
| `Slider` | `label`, `min`, `max`, `value` | Continuous range slider |
| `SegmentedControl` | `options`, `value` | Apple-style pill segmented switcher |
| `Rating` | `value`, `max` | Interactive star rating input |
| `FileUpload` | `label`, `accept`, `multiple` | File dropzone & picker |

### Buttons & Actions
| Element | Key Properties | Description |
| --- | --- | --- |
| `Button` | `id`, `text`, `variant`, `size`, `href`, `onClick`, `fullWidth`, `disabled` | Primary/soft/surface/outline/ghost action button |
| `ToggleButton` | `text`, `pressed`, `size` | Stateful pressable toggle button |
| `SplitButton` | `text`, `variant`, `items` | Primary action paired with floating dropdown menu |
| `DropDownButton` | `text`, `items` | Button opening a floating Acrylic action menu |
| `IconButton` | `icon`, `variant`, `onClick` | Compact square icon button |
| `ThemeToggle` | `variant`, `cookie` | Built-in Light/Dark theme switcher with cookie persistence |

### Data Display, Feedback & Typography
| Element | Key Properties | Description |
| --- | --- | --- |
| `Header` | `text`, `level` (`"1"`–`"4"`) | Display heading |
| `Text` | `text`, `variant` | Selectable body or muted copy |
| `Badge` | `text`, `variant` | Status or category pill |
| `Avatar` | `name`, `src` | Circular user photo or initials monogram |
| `Kbd` | `text` | Keyboard shortcut keycap |
| `Table` | `headers`, `rows` | Structured Slate data table |
| `DataList` | `items` | Key-value metadata grid |
| `TreeView` | `items` | Collapsible hierarchical tree |
| `Accordion` | `title`, `text`, `open` | Win11 Expander / disclosure panel |
| `Gauge` / `Progress` | `value`, `label`, `max` | Metric progress bar / radial readout |
| `Alert` / `InfoBar` | `title`, `text`, `variant` | Inline semantic callout banner |
| `Toast` | `title`, `text`, `variant`, `actionText`, `open` | Floating notification toast |
| `TeachingTip` | `title`, `text`, `actionText`, `open` | Contextual coaching popover |
| `Popover` / `HoverCard` / `Menu` / `Dialog` | `label`, `title`, `text`, `children` | Floating Acrylic overlays & modals |
| `Image` / `Icon` / `Code` | `src`, `alt`, `name`, `text` | Media, Bootstrap/vector icons, and monospace code blocks |

---

## Reactive UI Directives

Aloft supports reactive directives identically across **Web** and **Native Rust**:

### Conditional Visibility (`show` / `visibleIf`)

```aloft
Alert(title: "Error", text: "${errorMessage}", variant: "error", show: "errorMessage")
```

### List Rendering (`repeat` / `forEach` + `as`)

```aloft
Column(gap: "sm", repeat: "items", as: "row", children: [
    Card(title: "${row.name}", text: "${row.summary}")
])
```

### Dynamic Mounting, Slots & Native UI Control

Swap mounted sub-trees, update named layout/component slots, toggle visibility, and fire UI notifications directly from `update` handlers — identical across Web and Native Rust:

```aloft
update openSettings() {
    mount("#main-slot", "SettingsPanel")
    setSlot("header-actions", "SaveToolbar")
    setTitle("Settings — MyPortal")
    show("#settingsHelp")
    toast("Settings opened", "info")
}

update resetWorkspace() {
    clearSlot("header-actions")
    unmount("#main-slot")
    hide("#settingsHelp")
}
```

---

## Theming (`theme` & Light/Dark Mode)

Define your brand tokens in a `theme` file and reference it in `::project` or `::page`:

```aloft
theme BrandTheme {
    primary: "#2563eb"
    secondary: "#7c3aed"
    green: "#16a34a"
    red: "#dc2626"
    blue: "#0284c7"
}
```

Include `ThemeToggle(variant: "ghost")` anywhere in your UI — Aloft persists the user's light/dark preference automatically via cookie on Web and `AloftThemeTokens` on Native Rust.

---

## Customizing Styles in Java (`StyleModule`)

For advanced design systems, subclass `DefaultModule` (in `io.extendedweb.aloft.lib`) to customize CSS classes, variant mappings, or ARIA attributes on any of the 84 elements:

```java
package com.example.plugins;

import io.extendedweb.aloft.lib.DefaultModule;
import io.extendedweb.aloft.lib.ModuleElement;

public class CustomBrandStyle extends DefaultModule {

    @Override
    protected ModuleElement buttonAloftElement(ModuleElement e) {
        super.buttonAloftElement(e);
        e.addSubclasses("button", "brand", "btn-solid color-accent");
        e.addAttributes("button", "data-brand", "acme");
        return e;
    }
}
```

> **Note for Java Plugin Authors:** When calling `AloftElement.var("key")` inside `String.valueOf(...)`, cast to `(Object)`: `String.valueOf((Object) var("key"))` to avoid Java's `char[]` overload ambiguity. A.IDE's Java diagnostics (`JAVA001`) flag this automatically.

---

## Next Step

Learn how to persist data cleanly with **[05 — Models, Database ORM & Versioned Migrations](05-models-database-migrations.md)**.
