# 03 — The `.aloft` Language Guide

> **Audience:** Beginner → Advanced. Covers every syntax element, top-level declaration, and universal compilation rule in `.aloft`.

---

## 1. File Organization & Imports

Every `.aloft` source file uses `source` statements at the top to pull in sibling declarations:

```aloft
source ./AppTheme.aloft
source ./UserModel.aloft
source ./SharedHelpers.aloft
```

Paths are resolved relative to the current file. By convention, place **one top-level declaration per file** inside `src/`.

### Comments

```aloft
// Single-line comment

/*
 * Multi-line block comment
 */
```

---

## 2. Variables, Types & Expressions

### Declaring Variables

```aloft
var count = 0
var title = "Hello Aloft"
var active = true
var nothing = null
var tags = ["web", "rust", "mobile"]
var user = { name: "Ada", role: "admin" }
```

Typed model/class fields support: `string`, `int`, `long`, `float`, `double`, `bool`, `date`, `datetime`, `json`, `text`, `dynamic`, and custom class/model names.

### String Interpolation

Use `${...}` inside strings in component properties or expressions:

```aloft
Text(text: "Hello, ${username}!")
Text(text: "Signed in as ${User::name}")     // Static session model variable
Text(text: "Item: ${item.title}")            // Inside a repeat loop
```

### Control Flow

```aloft
if (score >= 90) {
    grade = "A"
} else if (score >= 80) {
    grade = "B"
} else {
    grade = "C"
}

while (count < 5) {
    count += 1
}
```

### Built-In Existence Checks (`isset` & `empty`)

Aloft includes first-class null/emptiness predicates (compilable to Java, JS, and Rust):

```aloft
if (!isset(token) || empty(token)) {
    this.error = "Missing token"
    return
}
```

### Element Selectors (`#id`)

Any UI element with an `id: "emailInput"` property can be read or mutated directly inside `update` blocks:

```aloft
var email = #emailInput.value.trim()
#statusLabel.textContent = "Saved!"
#submitBtn.disabled = true
#errorBanner.hidden = false
```

Supported properties on `#id` across Web DOM and Native Rust:
- `.value`
- `.textContent` / `.innerText`
- `.className`
- `.hidden`
- `.disabled`

---

## 3. All 10 Top-Level Declarations

### 3.1 `::project` (Singleton Application Manifest)

Declares your application's identity, theme, and active route group:

```aloft
source ./MyTheme.aloft
source ./MyRoutes.aloft

::project MyPortal {
    name: "MyPortal"
    version: "1.0.0"
    theme: MyTheme
    routes: default
}
```

### 3.2 `::routes` (Route Table)

Maps URL paths to `::page` declarations (note that paths are unquoted):

```aloft
source ./HomePage.aloft
source ./LoginPage.aloft
source ./DashboardPage.aloft

::routes default {
    HomePage: /
    LoginPage: /login
    DashboardPage: /dashboard
}
```

### 3.3 `::page` (Routable Screen)

A `::page` defines document metadata, optional `through` middleware, an optional `layout`, and a `child` UI tree:

```aloft
::page DashboardPage through auth {
    title: "Dashboard — MyPortal"
    favicon: /images/favicon.png
    theme: MyTheme
    description: "Authenticated user workspace"
    child: DashboardView()
}
```

Multiple middleware guards can be chained with commas:

```aloft
::page AdminPanelPage through auth, admin {
    title: "Admin Panel"
    child: AdminView()
}
```

### 3.4 `component` (Reactive UI Unit)

Components combine reactive state (`var`), a UI tree (`mount:`), event handlers (`update`), and static variable listeners (`on Model::field`):

```aloft
component CounterCard {
    var count = 0

    mount: Card(
        title: "Counter",
        children: [
            Header(text: "Count: ${count}", level: "2"),
            Row(gap: "sm", children: [
                Button(text: "+1", variant: "primary", onClick: "increment"),
                Button(text: "Reset", variant: "outline", onClick: "reset")
            ])
        ]
    )

    update increment() {
        this.count = this.count + 1
    }

    update reset() {
        this.count = 0
    }
}
```

> **Important Rule:** `update` functions are **void** state-mutation handlers — assign to `this.<prop>` or `#id.<prop>` rather than returning values.

### 3.5 `element` (Custom Reusable Primitive)

Define reusable custom UI building blocks (ideal for design libraries and `.aloft` modules):

```aloft
element StatTile {
    var label = "Metric"
    var value = "0"

    mount: Card(children: [
        Text(text: "${label}", variant: "muted"),
        Header(text: "${value}", level: "2")
    ])
}
```

### 3.6 `model` (Database Schema & ORM Entity)

Declares a persistent table backed by JFlux 1.2.1 (`*` marks required fields, `::` marks session-cached static fields, `(...)` marks hidden fields):

```aloft
model User {
    table: "users"
    primaryKey: "id"
    timestamps: true
    softDeletes: true

    id int
    *::name string          // Required + session-cached static variable
    *email string           // Required (NOT NULL)
    (password) string       // Hidden from JSON serialization
    role string = "member"
}
```

See [05 — Models, Database ORM & Versioned Migrations](05-models-database-migrations.md) for all modifiers, timestamps, soft deletes, and queries.

### 3.7 `query` (Named Typed Query)

Declare reusable named queries bound to models for backend execution:

```aloft
query findUserByEmail(email) {
    from: User
    where: { email: email }
    first: true
}

query countUsers {
    from: User
    action: "count"
}
```

### 3.8 `class` (Universal Shared Class)

Universal `class` declarations compile cleanly into **Java** (backend), **JavaScript** (web SPA), AND **Rust** (native desktop/mobile) — write validation, pricing, or domain logic once and run it identically everywhere:

```aloft
class PriceCalculator {
    var taxRate = 0.08

    PriceCalculator(rate) {
        this.taxRate = rate
    }

    total(subtotal) {
        return subtotal + (subtotal * this.taxRate)
    }
}
```

### 3.9 `::callable` (Server-Side RPC Endpoint)

`::callable` declares a backend endpoint automatically exposed to your frontend over Aloft's typed RPC transport:

```aloft
::callable calculateQuote(amount) {
    var calc = new PriceCalculator(0.08)
    return { total: calc.total(amount) }
}
```

### 3.10 `theme` (Design System Palette)

Defines light and dark tokens compiled into Radix 12-step OKLCH scales for both Web CSS and Rust `AloftThemeTokens`:

```aloft
theme BrandTheme {
    primary: "#2563eb"
    secondary: "#7c3aed"
    green: "#16a34a"
    red: "#dc2626"
    blue: "#0284c7"
}
```

---

## 4. Navigation & Dynamic Component Mounting

### Page Navigation (`goto`)

```aloft
update goHome() {
    goto "/dashboard"
}
```

- On Web: performs a zero-flicker SPA transition (fetching only changed views and caching by SHA-256 hash in `localStorage`).
- On Rust Desktop/Mobile: compiles directly to `ctx.navigate("/dashboard")`.

### Calling Built-In Modules

All 23 built-in `@extendedweb/*` modules are available directly as top-level classes in `.aloft` code across Web, Java Server, and Native Rust:

```aloft
update handleNativeActions() {
    var photo = Camera.capture({ quality: 0.9 })
    var mask = Bitwise.setBit(5, 1)
    var greeting = Intl.t("welcome", { name: "Ada" })
    var token = SecureStorage.get("session_token")
    AppLinks.openUrl("https://extendedweb.io")
}
```

---

## 5. How Universal Compilation Works

When you run `aloft build`, the ANTLR4 parser builds a single canonical **Intermediate Representation (`AloftAppIR`)** and feeds it into target emitters:

| `.aloft` Construct | Web / JS Target | Java 25 Backend Target | Native Rust Target (`aloft-runtime`) |
| --- | --- | --- | --- |
| `model` & `query` | Typed RPC payloads | `_AloftModel` + JFlux SQL ORM | Remote RPC client (`AloftRpcClient`) |
| `::callable` | Auto-generated async RPC proxy | Jetty 12 Core route + dispatcher | `AloftRpcClient` JSON/TLS 1.3 call |
| `class` | ES class bundle | Compiled Java class | Rust struct + `impl` in `src/classes/` |
| `component` / `::page` | Aloft OS UI HTML + reactive JS | SSR/SPA template + `/state` sync | `UiNode` tree (`taffy` + `tiny-skia` + `cosmic-text`) |
| `Camera.capture(...)` etc. | `window.Aloft.native.*` bridge | Server `@AloftExport` handler | `ctx.capabilities.invoke(...)` -> Rust / JNI / Swift FFI |

---

## Next Step

Explore all 84 built-in components and theming customization in **[04 — Aloft OS UI & Theming](04-ui-and-theming.md)**.
