package io.extendedweb.aloft.server.run.cli.commands.keywords;

import com.fortrow.jflux.todash.__;
import io.extendedweb.aloft.server.run.cli.Help;
import io.extendedweb.aloft.server.run.cli.commands.base.Command;
import io.extendedweb.aloft.server.run.cli.commands.base.HandlesCommands;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * CLI command {@code aloft new <ProjectName> [--out <dir>]} that scaffolds a complete
 * full-stack Aloft project with Radix UI theme, session-scoped static model variables,
 * auth middleware, reactive templates, and {@code settings.json}.
 */
public class New extends HandlesCommands {

    public New(Command command) {
        super(command);
    }

    @Override
    public void run() {
        String rawName = command.getBase() != null ? command.getBase().getValue() : null;
        if (rawName == null || rawName.isBlank()) {
            rawName = flagValue("name");
        }
        if (rawName == null || rawName.isBlank()) {
            rawName = "MyAloftApp";
        }
        String outFlag = flagValue("out");
        Path projectDir = (outFlag != null && !outFlag.isBlank())
                ? Path.of(outFlag).toAbsolutePath()
                : Path.of(rawName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+", "-")).toAbsolutePath();

        try {
            scaffoldProject(rawName, projectDir);
            __.printPrettyLn("Created Aloft project '" + rawName + "' at " + projectDir, __.TextColor.GREEN);
            __.printPrettyLn("Next steps:", __.TextColor.BLUE);
            __.printPrettyLn("  cd " + projectDir.getFileName(), __.TextColor.WHITE);
            __.printPrettyLn("  aloft dev", __.TextColor.WHITE);
        } catch (IOException e) {
            command.exit("Failed to create project: " + e.getMessage(), 1);
        }
    }

    public static Path scaffoldProject(String rawName, Path projectDir) throws IOException {
        String safeName = rawName.replaceAll("[^A-Za-z0-9_]", "");
        if (safeName.isBlank() || !Character.isLetter(safeName.charAt(0))) {
            safeName = "AloftApp";
        }
        String slug = safeName.toLowerCase(Locale.ROOT);
        Path srcDir = projectDir.resolve("src");
        Files.createDirectories(srcDir);

        Files.writeString(projectDir.resolve("settings.json"), """
                {
                  "project": {
                    "name": "%s",
                    "package": "io.extendedweb.%s",
                    "project-file": "src/Project.aloft",
                    "version": "1.0.0"
                  },
                  "server": {
                    "endpoints": {
                      "api": "/ajax",
                      "public": "/api",
                      "state": "/state",
                      "javascript": "/js",
                      "stylesheets": "/css",
                      "images": "/image",
                      "files": "/attachments"
                    }
                  },
                  "databases": [
                    {
                      "connection": {
                        "name": "default",
                        "type": "sqlite",
                        "path": "%s.sqlite"
                      }
                    }
                  ],
                  "build": {
                    "outDir": "dist",
                    "styleFramework": "aloft-ui",
                    "targets": {
                      "backend": { "enabled": true, "mode": "fullstack", "httpPort": 8080 },
                      "web": { "enabled": true, "mobileWeb": true, "pwa": true }
                    }
                  }
                }
                """.formatted(safeName, slug, slug), StandardCharsets.UTF_8);

        Files.writeString(srcDir.resolve("Theme.aloft"), """
                theme AppTheme {
                    primary: "#3e63dd"
                    secondary: "#6e56cf"
                    red: "#e5484d"
                    green: "#30a46c"
                    blue: "#0090ff"
                    icons: default
                    style: default
                    defaultMode: "light"
                    cookieName: "aloft_theme"
                    dark: {
                        primary: "#3e63dd",
                        secondary: "#6e56cf",
                        accent: "#9eb1ff",
                        background: "#111113",
                        surface: "#18191b",
                        border: "#363a3f",
                        text: "#edeef0"
                    }
                }
                """, StandardCharsets.UTF_8);

        Files.writeString(srcDir.resolve("UserModel.aloft"), """
                model User {
                    table: "users"
                    primaryKey: "id"
                    timestamps: true
                    fillable: ["name", "email", "password", "role"]
                    hidden: ["password"]

                    id int
                    *::name string
                    *email string
                    (password) string
                    role string = "member"
                }

                query findUserByEmail(email) {
                    from: User
                    where: { email: email }
                    first: true
                }
                """, StandardCharsets.UTF_8);

        Files.writeString(srcDir.resolve("AccountMenu.aloft"), """
                component AccountMenu {
                    ::fullName string = "Guest"

                    on User::name(next, prev) {
                        this.fullName = next;
                    }

                    update signOut() {
                        logout();
                        goto "/login";
                    }

                    mount: Row(
                        children: [
                            Text(text: "Signed in as ${User::name}", inline: true),
                            Button(text: "Sign Out", variant: "ghost", size: "sm", onClick: "signOut")
                        ]
                    )
                }
                """, StandardCharsets.UTF_8);

        Files.writeString(srcDir.resolve("HomePage.aloft"), """
                component HomeView {
                    items list
                    statusText string = ""

                    update addNote() {
                        this.statusText = "Saved!";
                    }

                    mount: Container(
                        children: [
                            NavBar(brand: "%s", children: [
                                Link(href: "/", text: "Home"),
                                Link(href: "/account", text: "Account"),
                                Link(href: "/login", text: "Sign In")
                            ]),
                            Hero(children: [
                                Header(text: "Welcome to %s", level: "h1"),
                                Text(text: "Full-stack Java + Rust native apps from one Aloft codebase.")
                            ]),
                            Card(title: "Quick Start", children: [
                                Text(text: "Edit src/HomePage.aloft and save to see instant hot reload."),
                                AccountMenu()
                            ])
                        ]
                    )
                }

                ::page HomePage {
                    title: "%s"
                    theme: "AppTheme"
                    child: HomeView()
                }
                """.formatted(safeName, safeName, safeName), StandardCharsets.UTF_8);

        Files.writeString(srcDir.resolve("LoginPage.aloft"), """
                component LoginForm {
                    errorMsg string = ""

                    update doLogin() {
                        u = findUserByEmail(#email.value);
                        if (u isset) {
                            login(u);
                            goto "/account";
                        } else {
                            this.errorMsg = "Invalid credentials.";
                        }
                    }

                    mount: Container(
                        children: [
                            Card(title: "Sign In", children: [
                                Text(text: "${this.errorMsg}", show: "errorMsg"),
                                Input(id: "email", label: "Email", placeholder: "demo@aloft.dev"),
                                Input(id: "password", type: "password", label: "Password"),
                                Button(text: "Sign In", variant: "primary", onClick: "doLogin")
                            ])
                        ]
                    )
                }

                ::page LoginPage {
                    title: "Sign In — %s"
                    theme: "AppTheme"
                    child: LoginForm()
                }

                ::page AccountPage through auth {
                    title: "Account — %s"
                    theme: "AppTheme"
                    child: Container(
                        children: [
                            Card(title: "Your Account", children: [
                                Text(text: "Hello, ${User::name}!"),
                                AccountMenu()
                            ])
                        ]
                    )
                }
                """.formatted(safeName, safeName), StandardCharsets.UTF_8);

        Files.writeString(srcDir.resolve("Routes.aloft"), """
                source ./HomePage.aloft
                source ./LoginPage.aloft

                ::routes default {
                    HomePage: /
                    LoginPage: /login
                    AccountPage: /account
                }
                """, StandardCharsets.UTF_8);

        Files.writeString(srcDir.resolve("Project.aloft"), """
                source ./Theme.aloft
                source ./UserModel.aloft
                source ./AccountMenu.aloft
                source ./Routes.aloft

                ::project %s {
                    name: "%s"
                    version: "1.0.0"
                    theme: AppTheme
                    routes: [default]
                }
                """.formatted(safeName, safeName), StandardCharsets.UTF_8);

        return projectDir;
    }

    @Override
    public Help help() {
        return null;
    }
}
