# 02 — Build Your First Full-Stack App (Task Board Tutorial)

> **Audience:** Beginners and developers learning Aloft by building a real, working full-stack app.

In this 10-minute tutorial, you will build **TaskBoard** — a full-stack app with:
- A light/dark **Theme**
- A SQLite database with **`User`** and **`Task`** models and **versioned migrations**
- A **backend `::callable`** API
- A reactive **UI component** with live state, list rendering, and interactive buttons
- **Authentication** (`through auth`) and **per-session static variables** (`${User::name}`)

---

## Step 1: Scaffold the Project

```bash
aloft new TaskBoard --out ./task-board
cd task-board
```

Open `settings.json` and make sure a local SQLite database is configured:

```json
{
  "project": {
    "name": "TaskBoard",
    "package": "com.example.taskboard",
    "version": "1.0.0",
    "project-file": "src/Project.aloft"
  },
  "databases": [
    {
      "connection": {
        "name": "default",
        "type": "sqlite",
        "path": "taskboard.sqlite"
      }
    }
  ],
  "modules": [
    "@extendedweb/websockets"
  ]
}
```

---

## Step 2: Define Your Theme (`src/AppTheme.aloft`)

Aloft OS UI generates full 12-step light & dark color scales automatically from just a few brand hex values:

```aloft
theme AppTheme {
    primary: "#2563eb"
    secondary: "#7c3aed"
    green: "#16a34a"
    red: "#dc2626"
}
```

---

## Step 3: Define Database Models (`src/UserModel.aloft` & `src/TaskModel.aloft`)

Create `src/UserModel.aloft`:

```aloft
model User {
    timestamps: true
    softDeletes: true

    id int
    *::name string
    *email string
    (password) string
    role string = "member"
}
```

Notice the three Aloft field modifiers on `User`:
- **`*`** (`*email`, `*::name`) — Marks a field as **required** (`NOT NULL`).
- **`::name`** — A **static session variable**. Once a user logs in, `User::name` is cached automatically for their session, rendered directly in `${User::name}` templates, and pushed live across browser tabs whenever it changes.
- **`(password)`** — Wrapped in parentheses to mark it **hidden**. Aloft never serializes `(password)` in API responses or JSON output.

Create `src/TaskModel.aloft`:

```aloft
model Task {
    id int
    *title string
    done bool = false
    ownerId int
}
```

Now run Aloft's versioned migration tool to create the SQLite tables:

```bash
aloft migrate
aloft migrate status
```

You'll see:

```text
  ✓ Migrated table 'users' (batch 1)
  ✓ Migrated table 'tasks' (batch 1)
  [APPLIED  batch=1 0001_users_...] User -> users
  [APPLIED  batch=1 0002_tasks_...] Task -> tasks
```

> **Tip:** If you ever want to undo the last migration batch, run `aloft migrate rollback --steps 1`.

---

## Step 4: Create a Backend RPC Callable (`src/TaskApi.aloft`)

Server-side logic lives in `::callable` functions. Callables run securely on the Java 25 server and can be invoked directly from frontend `update` handlers without manually writing `fetch()` boilerplate.

```aloft
source ./TaskModel.aloft

::callable addTask(title) {
    if (empty(title)) {
        return { ok: false, error: "Title cannot be empty" }
    }
    return { ok: true, title: title, done: false }
}
```

---

## Step 5: Build the Reactive UI Component (`src/BoardComponent.aloft`)

Notice there is **zero raw HTML or CSS** — Aloft OS UI components handle responsive layout, accessible ARIA attributes, keyboard navigation, and dark mode automatically:

```aloft
source ./TaskApi.aloft

component BoardComponent {
    var tasks = [
        { title: "Install Aloft CLI", done: true },
        { title: "Build my first full-stack component", done: false }
    ]
    var notice = ""

    mount: Container(children: [
        NavBar(
            brand: "TaskBoard",
            sticky: true,
            end: Row(gap: "sm", children: [
                Badge(text: "Signed in: ${User::name}", variant: "soft primary"),
                ThemeToggle(variant: "ghost")
            ])
        ),
        Column(gap: "lg", children: [
            Header(text: "Your Tasks", level: "1"),
            Card(
                title: "Add a New Task",
                children: [
                    Row(gap: "sm", children: [
                        TextBox(id: "newTaskInput", placeholder: "What needs to be done?"),
                        Button(text: "Add Task", variant: "primary", onClick: "handleAdd")
                    ]),
                    Text(text: "${notice}", variant: "muted", show: "notice")
                ]
            ),
            Card(
                title: "Active Checklist",
                children: [
                    Column(gap: "sm", repeat: "tasks", as: "item", children: [
                        Row(gap: "sm", justify: "between", children: [
                            Text(text: "${item.title}"),
                            Badge(text: "${item.done}", variant: "outline")
                        ])
                    ])
                ]
            )
        ])
    ])

    update handleAdd() {
        var title = #newTaskInput.value.trim()
        if (empty(title)) {
            this.notice = "Please enter a task title first."
            return
        }
        this.notice = "Added: " + title
        #newTaskInput.value = ""
    }

    on User::name(next, prev) {
        this.notice = "Welcome, " + next + "!"
    }
}
```

### What Just Happened?
- `#newTaskInput.value` reads/writes the element with `id: "newTaskInput"` across **both** Web DOM and Native Rust!
- `show: "notice"` hides the helper message automatically whenever `notice` is empty.
- `repeat: "tasks", as: "item"` renders a row for every object in `this.tasks`.
- `on User::name(next, prev)` reacts automatically whenever the logged-in user's name updates in any tab.

---

## Step 6: Wire Up Pages, Routes, and Project Manifest

Create `src/BoardPage.aloft`:

```aloft
source ./AppTheme.aloft
source ./BoardComponent.aloft

::page BoardPage {
    title: "TaskBoard — Aloft"
    theme: AppTheme
    child: BoardComponent()
}
```

> To require login on a page, simply add `through auth` right after the page name:
> `::page BoardPage through auth { ... }`

Create `src/Routes.aloft`:

```aloft
source ./BoardPage.aloft

::routes default {
    BoardPage: /
}
```

Create `src/Project.aloft`:

```aloft
source ./AppTheme.aloft
source ./Routes.aloft

::project TaskBoard {
    name: "TaskBoard"
    version: "1.0.0"
    theme: AppTheme
    routes: default
}
```

---

## Step 7: Run Locally & Compile for Production

```bash
# Start live hot-reload development server
aloft dev
```

Visit `http://localhost:8181`, type a task, click **Add Task**, and toggle dark mode with the navbar switcher!

When you're ready to ship:

```bash
# Compile AOT Web SPA + standalone Java 25 production backend
aloft build --targets web,backend

# Or compile a native Rust desktop app too!
aloft build --targets web,backend,desktop
```

---

## Next Steps

- Learn every language feature in **[03 — The `.aloft` Language Guide](03-language-guide.md)**.
- Explore all 84 UI components in **[04 — Aloft OS UI & Theming](04-ui-and-theming.md)**.
- Open your project visually in **[11 — A.IDE (`aide`) Guide](11-aide-ide-guide.md)**.
