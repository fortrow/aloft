package io.extendedweb.aloft.server.compiler.compile.base.objects;

import io.extendedweb.aloft.lib.application.cache.RouteCache;
import io.extendedweb.aloft.lib.http.supporting.Route;
import io.extendedweb.aloft.server.compiler.compile.base.AloftCompiler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RoutesCompilerTest {

    @Test
    void compilesDefaultAndApiVersionedRoutesWithPagesModelsAndCallables(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("HomeComp.aloft"), """
                component HomeComp {
                    *text string
                    mount: Centered(child: Text(text: "Home"))
                }
                """);
        Files.writeString(tempDir.resolve("HomePage.aloft"), """
                source ./HomeComp.aloft
                ::page HomePage {
                    title: "Home"
                    child: HomeComp(text: "Home")
                }
                """);
        Files.writeString(tempDir.resolve("User.aloft"), """
                model User {
                    *username string
                    *email string
                }
                """);
        Files.writeString(tempDir.resolve("AuthApi.aloft"), """
                callable LoginAction through csrf {
                    method: post
                    format: json
                    main(...params) {
                        return { ok: true }
                    }
                }

                ::callable ProfileApi {
                    callable getMe() {
                        return { me: true }
                    }
                }
                """);
        Files.writeString(tempDir.resolve("Routes.aloft"), """
                source ./HomePage.aloft
                source ./User.aloft
                source ./AuthApi.aloft

                ::routes default through securityHeaders {
                    HomePage: /
                }

                ::routes api/v1 through auth, rateLimit {
                    User: /users
                    LoginAction: /login
                    ProfileApi: /profile
                }
                """);
        Path entry = tempDir.resolve("Project.aloft");
        Files.writeString(entry, """
                source ./Routes.aloft

                ::project FullStackApp {
                    name: "FullStackApp"
                    routes: [default, api/v1]
                }
                """);

        AloftCompiler compiler = new AloftCompiler(entry.toFile(), false);
        assertFalse(compiler.hasErrors(), () -> "Unexpected compile errors: " + compiler.getErrors());

        RouteGroupAloftObject defaultGroup = compiler.getRegister().getRouteGroup("default");
        assertNotNull(defaultGroup);
        assertTrue(defaultGroup.isDefaultGroup());
        assertEquals("", defaultGroup.getPrefix());
        assertEquals(List.of("securityHeaders"), defaultGroup.getMiddlewareNames());
        assertEquals(1, defaultGroup.getRoutes().size());

        RouteGroupAloftObject apiV1 = compiler.getRegister().getRouteGroup("api/v1");
        assertNotNull(apiV1);
        assertFalse(apiV1.isDefaultGroup());
        assertEquals("/api/v1", apiV1.getPrefix());
        assertEquals(List.of("auth", "rateLimit"), apiV1.getMiddlewareNames());

        RouteCache cache = compiler.getProjectObject().buildRouteCache();

        // Base server route from ::routes default
        Route home = cache.lookup("/", "GET");
        assertNotNull(home);
        assertEquals(Route.RouteTargetType.PAGE, home.getTargetType());
        assertEquals("HomePage", home.getTargetName());
        assertEquals("default", home.getRouteGroup());
        assertEquals(List.of("securityHeaders"), home.getMiddlewareNames());

        // Model CRUD routes prefixed with /api/v1
        Route listUsers = cache.lookup("/api/v1/users", "GET");
        Route createUser = cache.lookup("/api/v1/users", "POST");
        Route getUser = cache.lookup("/api/v1/users/42", "GET");
        Route updateUser = cache.lookup("/api/v1/users/42", "PATCH");
        Route deleteUser = cache.lookup("/api/v1/users/42", "DELETE");
        assertNotNull(listUsers);
        assertNotNull(createUser);
        assertNotNull(getUser);
        assertNotNull(updateUser);
        assertNotNull(deleteUser);
        assertEquals(Route.RouteTargetType.MODEL, listUsers.getTargetType());
        assertEquals("User", listUsers.getTargetName());
        assertEquals(List.of("auth", "rateLimit"), listUsers.getMiddlewareNames());

        // Callable block route (merges group + callable middleware)
        Route login = cache.lookup("/api/v1/login", "POST");
        assertNotNull(login);
        assertEquals(Route.RouteTargetType.CALLABLE, login.getTargetType());
        assertEquals("LoginAction", login.getTargetName());
        assertEquals(List.of("auth", "rateLimit", "csrf"), login.getMiddlewareNames());

        // Callable class route
        Route profile = cache.lookup("/api/v1/profile", "POST");
        assertNotNull(profile);
        assertEquals(Route.RouteTargetType.CALLABLE, profile.getTargetType());
        assertEquals("ProfileApi", profile.getTargetName());
    }

    @Test
    void rejectsUnknownTargetDuplicateRoutesAndDuplicateGroupNames(@TempDir Path tempDir) throws Exception {
        // 1. Unknown Page/Model/Callable target
        Path unknownTarget = tempDir.resolve("UnknownTarget.aloft");
        Files.writeString(unknownTarget, """
                ::routes api {
                    DoesNotExist: /missing
                }
                """);
        AloftCompiler c1 = new AloftCompiler(unknownTarget.toFile(), false);
        assertTrue(c1.hasErrors());
        assertTrue(c1.getErrors().stream().anyMatch(e -> e.contains("DoesNotExist")));

        // 2. Duplicate route path + method in same group
        Path dupRoute = tempDir.resolve("DupRoute.aloft");
        Files.writeString(dupRoute, """
                callable ActionA { method: get }
                callable ActionB { method: get }

                ::routes api {
                    ActionA: /same
                    ActionB: /same
                }
                """);
        AloftCompiler c2 = new AloftCompiler(dupRoute.toFile(), false);
        assertTrue(c2.hasErrors());
        assertTrue(c2.getErrors().stream().anyMatch(e -> e.contains("Duplicate route")));

        // 3. Duplicate ::routes group name
        Path dupGroup = tempDir.resolve("DupGroup.aloft");
        Files.writeString(dupGroup, """
                callable Ping { method: get }
                ::routes api { Ping: /ping }
                ::routes api { Ping: /ping2 }
                """);
        AloftCompiler c3 = new AloftCompiler(dupGroup.toFile(), false);
        assertTrue(c3.hasErrors());
        assertTrue(c3.getErrors().stream().anyMatch(e -> e.contains("Duplicate ::routes")));
    }

    @Test
    void rejectsNonCallableClassAsRouteTarget(@TempDir Path tempDir) throws Exception {
        Path badClass = tempDir.resolve("BadClassRoute.aloft");
        Files.writeString(badClass, """
                class InternalHelper {
                    void doWork() { }
                }

                ::routes api {
                    InternalHelper: /internal
                }
                """);
        AloftCompiler compiler = new AloftCompiler(badClass.toFile(), false);
        assertTrue(compiler.hasErrors(), "Regular universal classes must not be mountable as routes");
        assertTrue(compiler.getErrors().stream().anyMatch(e -> e.contains("InternalHelper")));
    }
}
