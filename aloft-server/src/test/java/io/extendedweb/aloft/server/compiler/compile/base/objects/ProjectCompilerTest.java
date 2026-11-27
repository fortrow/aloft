package io.extendedweb.aloft.server.compiler.compile.base.objects;

import io.extendedweb.aloft.lib._AloftProject;
import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.lib.http.supporting.RequestType;
import io.extendedweb.aloft.server.compiler.compile.base.AloftCompiler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ProjectCompilerTest {

    @Test
    void compilesFakeProjectEndToEndFromConfig() {
        Path configPath = Path.of("fake-project/my-project.json");
        if (!Files.exists(configPath)) {
            configPath = Path.of("aloft-server/fake-project/my-project.json");
        }
        AppConfig config = new AppConfig(configPath.toAbsolutePath().toString());
        AloftCompiler compiler = new AloftCompiler(config, false);

        assertFalse(compiler.hasErrors(), () -> "Unexpected compile errors: " + compiler.getErrors());

        ProjectAloftObject projectObj = compiler.getProjectObject();
        assertNotNull(projectObj, "Expected ::project MyProject to be registered");
        assertEquals("MyProject", projectObj.getName());
        assertEquals("MyProject", projectObj.getDisplayName());
        assertEquals("/", projectObj.getContextPath());
        assertEquals(List.of("default"), projectObj.getRouteGroupNames());

        _AloftProject runtimeProject = compiler.getProject();
        assertNotNull(runtimeProject, "Expected runtime _AloftProject to be built");
        assertEquals("MyProject", runtimeProject.getProjectName());
        assertEquals("/", runtimeProject.getContext());
        assertNotNull(runtimeProject.getConfig().getRoute("/", RequestType.GET),
                "Expected GET / from ::routes default to be mounted in AppConfig cache");
    }

    @Test
    void compilesFullProjectPropertiesMultiRouteGroupsAndExcludesUnreferencedGroups(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("HomeComp.aloft"), """
                component HomeComp {
                    *text string
                    mount: Centered(child: Text(text: "Hi"))
                }
                """);
        Files.writeString(tempDir.resolve("HomePage.aloft"), """
                source ./HomeComp.aloft
                ::page HomePage {
                    title: "Home"
                    child: HomeComp(text: "Hi")
                }
                """);
        Files.writeString(tempDir.resolve("AboutPage.aloft"), """
                source ./HomeComp.aloft
                ::page AboutPage {
                    title: "About"
                    child: HomeComp(text: "About")
                }
                """);
        Files.writeString(tempDir.resolve("Routes.aloft"), """
                source ./HomePage.aloft
                source ./AboutPage.aloft

                ::routes default {
                    HomePage: /
                }

                ::routes extra {
                    AboutPage: /about
                }

                ::routes unusedGroup {
                    AboutPage: /never-mounted
                }
                """);
        Path entry = tempDir.resolve("App.aloft");
        Files.writeString(entry, """
                source ./Routes.aloft

                ::project AcmeApp {
                    name: "Acme Portal"
                    context: /portal
                    version: "2.1.0"
                    mode: "production"
                    theme: CorporateTheme
                    favicon: ^/assets/favicon.ico
                    routes: [default, extra]
                    modules: [ws, secapi]
                }
                """);

        AloftCompiler compiler = new AloftCompiler(entry.toFile(), false);
        assertFalse(compiler.hasErrors(), () -> "Errors: " + compiler.getErrors());

        ProjectAloftObject p = compiler.getProjectObject();
        assertNotNull(p);
        assertEquals("AcmeApp", p.getName());
        assertEquals("Acme Portal", p.getDisplayName());
        assertEquals("/portal", p.getContextPath());
        assertEquals("2.1.0", p.getVersion());
        assertEquals("production", p.getMode());
        assertEquals("CorporateTheme", p.getThemeName());
        assertEquals("^/assets/favicon.ico", p.getFaviconPath());
        assertEquals(List.of("default", "extra"), p.getRouteGroupNames());
        assertEquals(List.of("ws", "secapi"), p.getModuleNames());

        var cache = p.buildRouteCache();
        assertNotNull(cache.lookup("/", "GET"));
        assertNotNull(cache.lookup("/extra/about", "GET"));
        assertNull(cache.lookup("/unusedGroup/never-mounted", "GET"), "Unreferenced route group must not be mounted");

        _AloftProject runtime = compiler.getProject();
        assertNotNull(runtime);
        assertEquals("Acme Portal", runtime.getProjectName());
        assertEquals("/portal", runtime.getContext());
        assertEquals("2.1.0", runtime.getVersion());
        assertEquals(List.of("ws", "secapi"), runtime.getModules());
    }

    @Test
    void rejectsUnknownRouteGroupUnknownPropertyAndDuplicateProject(@TempDir Path tempDir) throws Exception {
        Path badRoute = tempDir.resolve("BadRoute.aloft");
        Files.writeString(badRoute, """
                ::project MissingRouteApp {
                    routes: nonexistent
                }
                """);
        AloftCompiler c1 = new AloftCompiler(badRoute.toFile(), false);
        assertTrue(c1.hasErrors(), "Unknown route group must produce a compiler error");
        assertTrue(c1.getErrors().stream().anyMatch(e -> e.contains("nonexistent")));

        Path badProp = tempDir.resolve("BadProp.aloft");
        Files.writeString(badProp, """
                ::project BadPropApp {
                    madeUpKey: "value"
                }
                """);
        AloftCompiler c2 = new AloftCompiler(badProp.toFile(), false);
        assertTrue(c2.hasErrors(), "Unknown property must produce a compiler error");
        assertTrue(c2.getErrors().stream().anyMatch(e -> e.contains("madeUpKey")));

        Path dupProj = tempDir.resolve("Dup.aloft");
        Files.writeString(dupProj, """
                ::project First { name: "One" }
                ::project Second { name: "Two" }
                """);
        AloftCompiler c3 = new AloftCompiler(dupProj.toFile(), false);
        assertTrue(c3.hasErrors(), "Duplicate ::project declarations must be rejected");
        assertTrue(c3.getErrors().stream().anyMatch(e -> e.contains("Duplicate ::project")));
    }

    @Test
    void handlesCircularSourceImportsSafely(@TempDir Path tempDir) throws Exception {
        Path a = tempDir.resolve("A.aloft");
        Path b = tempDir.resolve("B.aloft");
        Files.writeString(a, """
                source ./B.aloft
                ::project CycleSafe {
                    name: "CycleSafe"
                }
                """);
        Files.writeString(b, """
                source ./A.aloft
                """);

        AloftCompiler compiler = new AloftCompiler(a.toFile(), false);
        assertFalse(compiler.hasErrors(), () -> "Circular source imports should not fail or recurse infinitely: " + compiler.getErrors());
        assertNotNull(compiler.getProjectObject());
        assertEquals("CycleSafe", compiler.getProjectObject().getDisplayName());
    }
}
