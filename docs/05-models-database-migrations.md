# 05 — Models, Database ORM & Versioned Migrations

> **Audience:** Intermediate → Advanced. Covers `model` schemas, JFlux 1.2.1 ORM queries, multi-database setups, and versioned schema migrations with status & rollback.

---

## 1. Configuring Databases in `settings.json`

Aloft ships with **JFlux 1.2.1** database drivers supporting **SQLite**, **MySQL / MariaDB**, and **Redis**. You can configure one or multiple named connections in `settings.json`:

```json
{
  "databases": [
    {
      "connection": {
        "name": "default",
        "type": "sqlite",
        "path": "data/app.sqlite"
      }
    },
    {
      "connection": {
        "name": "analytics",
        "type": "mysql",
        "host": "127.0.0.1",
        "port": 3306,
        "database": "aloft_analytics",
        "username": "aloft",
        "password": "secret"
      }
    },
    {
      "connection": {
        "name": "cache",
        "type": "redis",
        "host": "127.0.0.1",
        "port": 6379,
        "password": "",
        "index": 0
      }
    }
  ]
}
```

For fast local tests or containers, you can also use `"path": ":memory:"` for in-memory SQLite, or override the SQLite path at runtime via `ALOFT_SQLITE_PATH`.

---

## 2. Defining `model` Declarations

```aloft
model User {
    table: "users"
    primaryKey: "id"
    timestamps: true
    softDeletes: true
    fillable: ["name", "email", "password", "role"]
    hidden: ["password"]

    id int
    *::name string          // Required (*) + static session variable (::)
    *email string           // Required (*) -> NOT NULL constraint
    (password) string       // Hidden attribute — stripped from JSON / API serialization
    role string = "member"  // Default value
}
```

### Field Modifier Cheat Sheet

| Syntax | Meaning |
| --- | --- |
| `*var_name type` | **Required** (`NOT NULL` column constraint) |
| `(var_name) type` | **Private / hidden** (kept server-side, excluded from client state & JSON serialization, e.g. `(password)`) |
| `::var_name type` | **Static** (session-linked variable synced natively wherever `${Model::var_name}` is used) |
| `*::var_name type` | **Required + static** (combines `*` and `::`) |
| `var_name type = value` | **Default value** when omitted on insert |

### Automatic Conventions (`_AloftModel`)
- **Table Name Inference:** `User` -> `users`, `Category` -> `categories`, `Status` -> `statuses`, `OrderItem` -> `order_items`.
- **Primary Key:** Defaults to auto-incrementing `id` unless overridden.
- **Mass-Assignment Protection:** `id` is guarded by default; customize via `fillable` / `guarded`.
- **Automatic Timestamps:** `created_at` and `updated_at` are managed automatically on insert/update.
- **Soft Deletes:** Opt in to `deleted_at` tracking so `delete()` soft-deletes records and `restore()` / `withTrashed()` / `onlyTrashed()` work out of the box.

---

## 3. Fluent Eloquent-Style ORM API (JFlux 1.2.1)

In compiled backend code and Java extensions, every `_AloftModel` exposes a fluent Laravel Eloquent-inspired query API:

```java
// Create
AloftModelObject user = User.create(Map.of(
    "name", "Ada Lovelace",
    "email", "ada@extendedweb.io",
    "role", "admin"
));

// Read & Filter
AloftModelObject found = User.find(1);
AloftModelCollection admins = User.where("role", "admin")
    .whereNotNull("email")
    .orderByDesc("created_at")
    .limit(20)
    .get();

// Pagination (returns data, total, per_page, current_page, last_page)
Map<String, Object> page = User.whereLike("email", "%@extendedweb.io")
    .latest()
    .paginate(1, 25);

// Update & Delete
found.update(Map.of("name", "Augusta Ada")); // Fires User::name static change event!
found.delete();                              // Soft delete if softDeletes enabled, else DELETE

// Soft Delete Queries
AloftModelCollection trashed = User.onlyTrashed().get();
User.where("id", 1).restore();
```

---

## 4. Versioned Schema Migrations (`AloftMigrationManager`)

Aloft tracks every schema migration in an internal `_aloft_migrations` table containing:

| Column | Purpose |
| --- | --- |
| `id` | Auto-incrementing migration sequence ID |
| `version` | Deterministic version tag (e.g., `0001_users_a3f8c21d`) |
| `batch` | Monotonic batch number for grouped rollbacks |
| `model_name` | Compiled `.aloft` model name (`User`) |
| `table_name` | Physical SQL table name (`users`) |
| `checksum` | SHA-256 fingerprint of table name, PK, timestamps, soft deletes, and all column definitions |
| `columns_json` | JSON list of columns at the time of migration (used for additive `ALTER TABLE` detection) |
| `applied_at` | ISO-8601 UTC timestamp |

### CLI Workflow

```bash
# 1. Inspect which models are PENDING, APPLIED, or MODIFIED
aloft migrate status --config settings.json

# 2. Apply pending or modified models in a new versioned batch (skips unchanged checksums)
aloft migrate --config settings.json
# (equivalent to `aloft migrate up --config settings.json`)

# 3. Roll back the last migration batch (or last N batches)
aloft migrate rollback --steps 1 --config settings.json
```

### How Smart Idempotency & Rollbacks Work
1. **Idempotent Re-Runs:** Running `aloft migrate` twice without schema changes compares the SHA-256 checksum against `_aloft_migrations` and cleanly skips unchanged tables.
2. **Additive Column Updates:** If you add a new field to an existing `model`, `aloft migrate status` marks it `MODIFIED`. Running `aloft migrate` records a new versioned row in the next batch and issues additive `ALTER TABLE "<table>" ADD COLUMN "<col>" <sqlType>` statements automatically.
3. **Safe Batch Rollbacks:** `aloft migrate rollback --steps N` reverts the last `N` batches in reverse order:
   - Tables **introduced** in a reverted batch are dropped (`DROP TABLE IF EXISTS`).
   - Tables that were created in an **earlier retained batch** and only modified in the reverted batch are **preserved** (never accidentally dropped!).
   - The reverted rows are removed from `_aloft_migrations`.

---

## Next Step

Learn how sessions, `through` middleware, static model variables (`::var`), and real-time WebSockets work together in **[06 — Routing, Auth & Reactive State](06-routing-auth-reactivity.md)**.
