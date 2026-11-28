# 06 — Routing, Auth, Middleware & Reactive State (`/state`)

> **Audience:** Intermediate → Advanced. Understand Aloft's SPA protocol, zero-boilerplate sessions, `through` route guards, static session variables (`::var`), and real-time WebSocket sync.

---

## 1. Client-Side SPA Navigation & View Caching

Aloft delivers fast single-page application transitions without shipping a heavy virtual-DOM framework:

- **`goto "/path"`** and **`Link(href: "/path")`**: Navigate cleanly between `::page` routes via Aloft's `/state` protocol.
- **`mount("ComponentName", "#targetId")`**: Dynamically replace a sub-tree inside any page or component.
- **SHA-256 `localStorage` View Caching (Web only):** Every compiled view carries a SHA-256 content hash. When navigating, the browser sends its cached hash table to `/state`; if unchanged, the server responds with a compact cache-hit confirmation instead of re-sending HTML.

---

## 2. Authentication, Sessions & `through` Middleware

Aloft includes production-ready session management out of the box (`AloftSessionManager`):

- Sessions are tracked via **`HttpOnly; SameSite=Lax`** `aloft_session` cookies (plus `Secure` automatically over HTTPS).
- Call **`login(user)`** after verifying credentials in a `::callable` or backend handler to bind the authenticated user and roles to the session.
- Call **`logout()`** to invalidate the session and broadcast a cross-tab sign-out event over WebSockets.

### Built-In Route Guards (`through`)

Attach one or more middleware guards directly to any `::page`:

```aloft
// Requires a signed-in session (redirects unauthenticated visitors to /login)
::page AccountPage through auth {
    title: "My Account"
    child: AccountView()
}

// Only accessible to signed-out visitors (redirects authenticated users to /)
::page LoginPage through guest {
    title: "Sign In"
    child: LoginView()
}

// Requires administrator role
::page AdminPage through auth, admin {
    title: "Admin Console"
    child: AdminView()
}

// Requires a specific custom role
::page BillingPage through auth, role:billing {
    title: "Billing"
    child: BillingView()
}
```

You can also register custom `through` middleware from any Java module using `AloftModuleMiddleware` (see [09 — Custom Modules SDK](09-custom-modules-sdk.md)).

---

## 3. Static Session Variables (`::var`) — Zero Redundant Fetches

Frequently displayed user attributes (such as `User::name`, `User::avatar`, or `Tenant::plan`) normally cause repetitive `/api/me` requests on every page load.

In Aloft, prefix any non-hidden model field with **`::`**:

```aloft
model User {
    id int
    *::name string
    ::plan string
    *email string
    (password) string
}
```

### How It Works Under the Hood
1. **One-Time Session Sync:** When a session starts or logs in, `/state` syncs all `::` static model values once along with a monotonic revision number (`staticVersions`).
2. **Native, Zero-Boilerplate Reactivity:** Simply reference `${User::name}` in any component or page. Aloft's runtime binds that node directly to the session's static variable — **you do not need to write `on User::name(...)` in components to keep the UI updated.**
3. **Automatic Invalidation & Cross-Tab Broadcast:** Whenever `User` updates `name` on the backend:
   - `_AloftModel.notifyStaticFieldChanged(...)` increments the model's static revision.
   - Connected clients receive the delta immediately over `/state` AND over **`@extendedweb/websockets`** (`/ws`), strictly scoped to that authenticated user's session, and natively re-render every bound `${User::name}` node across open tabs!

```aloft
// Zero boilerplate — every component using ${User::name} stays live automatically
component ProfileBadge {
    mount: Row(gap: "sm", children: [
        Avatar(name: "${User::name}"),
        Text(text: "${User::name}")
    ])
}
```

> **Optional Imperative Side-Effect Hook:** Only if you need an explicit custom side effect on change (such as triggering a native notification or logging analytics), you may optionally attach `on User::name(next, prev) { ... }` in one place — never repeat it across components just to display updated values.

---

## 4. Real-Time Push with Native RFC 6455 WebSockets

Aloft's built-in **`@extendedweb/websockets`** module upgrades `/ws` directly inside Jetty 12 Core (no servlet container overhead, full JDK 25 Virtual Threads):

- Automatic authentication binding from the `aloft_session` cookie.
- Strict per-user isolation for session/static/logout events.
- Topic-based pub/sub (`subscribe`, `unsubscribe`, `send`, `broadcast`) with automatic client reconnect.

```aloft
update joinChat() {
    WebSockets.connect("/ws")
    WebSockets.subscribe("room:general", onMessage)
    WebSockets.send("chat", { room: "general", text: "Hello everyone!" })
}
```

---

## Next Step

Explore every single one of Aloft's 23 built-in modules in **[07 — Built-In `@extendedweb/*` Modules](07-builtin-modules.md)**.
