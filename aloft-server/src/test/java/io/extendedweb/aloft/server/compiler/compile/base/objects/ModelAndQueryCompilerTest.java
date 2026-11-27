package io.extendedweb.aloft.server.compiler.compile.base.objects;

import com.fortrow.jflux.db.Db;
import com.fortrow.jflux.db.connectors.details.DbConnectionSqlLiteDetails;
import io.extendedweb.aloft.lib._AloftModel;
import io.extendedweb.aloft.lib._AloftQuery;
import io.extendedweb.aloft.lib.lang.structure.AloftQuery;
import io.extendedweb.aloft.lib.model.AloftModelCollection;
import io.extendedweb.aloft.lib.model.AloftModelObject;
import io.extendedweb.aloft.lib.model.AloftModelRelation;
import io.extendedweb.aloft.server.compiler.compile.base.AloftCompiler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ModelAndQueryCompilerTest {

    @Test
    void compilesLaravelInspiredModelAndExecutesCrudAgainstJFluxSqlite(@TempDir Path tempDir) throws Exception {
        Path aloftFile = tempDir.resolve("Models.aloft");
        Files.writeString(aloftFile, """
                model User {
                    table: "users"
                    primaryKey: "id"
                    timestamps: true
                    softDeletes: true
                    fillable: ["name", "email", "role", "password", "age", "active"]
                    hidden: ["password"]
                    hasMany: [Post, Comment]
                    hasOne: Profile
                    belongsTo: Organization

                    id int
                    *name string
                    *email string
                    (password) string
                    role string = "member"
                    age int = 18
                    active bool = true
                }

                model AuditLog@analytics {
                    timestamps: false
                    *event string
                    payload string
                }
                """);

        AloftCompiler compiler = new AloftCompiler(aloftFile.toFile(), false);
        assertFalse(compiler.hasErrors(), () -> "Unexpected compile errors: " + compiler.getErrors());

        ModelAloftObject userModelObj = compiler.getRegister().getModel("User");
        assertNotNull(userModelObj);
        assertEquals("users", userModelObj.getTableName());
        assertEquals("default", userModelObj.connectionName());
        assertTrue(userModelObj.usesTimestamps());
        assertTrue(userModelObj.usesSoftDeletes());
        assertEquals(7, userModelObj.getModelFields().size());
        assertEquals(4, userModelObj.getRelations().size());

        ModelAloftObject auditObj = compiler.getRegister().getModel("AuditLog");
        assertNotNull(auditObj);
        assertEquals("analytics", auditObj.connectionName());
        assertEquals("audit_logs", auditObj.getTableName());
        assertFalse(auditObj.usesTimestamps());

        Path sqliteFile = tempDir.resolve("aloft-test.sqlite");
        try (Db db = new Db(new DbConnectionSqlLiteDetails(sqliteFile.toString()))) {
            _AloftModel users = userModelObj.buildModel(db);
            assertEquals(AloftModelRelation.RelationType.HAS_MANY, users.getRelation("posts").getType());
            assertEquals("user_id", users.getRelation("posts").getForeignKey());
            assertEquals(AloftModelRelation.RelationType.BELONGS_TO, users.getRelation("organization").getType());

            // Migrate table via JFlux TableSchema (idempotent)
            users.migrate();
            users.migrate();

            // Create records (testing defaults, fillable, hidden, timestamps)
            Map<String, Object> aliceAttrs = new LinkedHashMap<>();
            aliceAttrs.put("name", "Alice");
            aliceAttrs.put("email", "alice@aloft.dev");
            aliceAttrs.put("password", "super-secret-hash");
            aliceAttrs.put("role", "admin");
            aliceAttrs.put("age", 31);
            aliceAttrs.put("notFillable", "ignored");
            AloftModelObject alice = users.create(aliceAttrs);

            assertTrue(alice.exists());
            assertNotNull(alice.getKey());
            assertEquals("Alice", alice.getString("name"));
            assertEquals("admin", alice.getString("role"));
            assertNotNull(alice.getString("created_at"));
            assertNull(alice.get("notFillable"));

            // Hidden field omitted from public map & JSON, retained in raw map
            assertFalse(alice.toMap().containsKey("password"));
            assertFalse(alice.toJson().contains("super-secret-hash"));
            assertEquals("super-secret-hash", alice.toRawMap().get("password"));

            // Second record uses default role="member" and age=18
            AloftModelObject bob = users.create(Map.of(
                    "name", "Bob",
                    "email", "bob@aloft.dev"
            ));
            assertEquals("member", bob.getString("role"));
            assertEquals(18, bob.getInt("age"));

            // Querying: all, find, where, orderBy, paginate
            assertEquals(2, users.count());
            assertEquals("Alice", users.find(alice.getKey()).getString("name"));
            AloftModelCollection admins = users.where("role", "admin").get();
            assertEquals(1, admins.size());
            assertEquals("alice@aloft.dev", admins.first().getString("email"));

            Map<String, Object> page1 = users.query().orderBy("name", "asc").paginate(1, 1);
            assertEquals(2L, page1.get("total"));
            assertEquals(2L, page1.get("last_page"));
            assertEquals(1, ((List<?>) page1.get("data")).size());

            // Update + dirty tracking
            bob.set("role", "editor");
            assertTrue(bob.isDirty("role"));
            bob.save();
            assertTrue(bob.isClean());
            assertEquals("editor", users.find(bob.getKey()).getString("role"));

            // Soft delete, withTrashed, onlyTrashed, restore, forceDelete
            bob.delete();
            assertTrue(bob.isTrashed());
            assertEquals(1, users.count());
            assertNull(users.find(bob.getKey()));
            assertEquals(2, users.withTrashed().count());
            assertEquals(1, users.onlyTrashed().count());

            bob.restore();
            assertFalse(bob.isTrashed());
            assertEquals(2, users.count());

            bob.forceDelete();
            assertEquals(1, users.withTrashed().count());
        }
    }

    @Test
    void compilesStandaloneNamedQueriesQuerySetClassesAndInlineQueries(@TempDir Path tempDir) throws Exception {
        Path aloftFile = tempDir.resolve("Queries.aloft");
        Files.writeString(aloftFile, """
                model User {
                    table: "users"
                    timestamps: true
                    softDeletes: false
                    fillable: ["name", "email", "role", "age"]

                    id int
                    *name string
                    *email string
                    role string = "member"
                    age int = 20
                }

                // 1. Standalone top-level named query classes callable by function name
                query findUsersByRole(role, minAge = 18) {
                    from: User
                    where: [
                        { col: "role", op: "=", val: role },
                        { col: "age", op: ">=", val: minAge }
                    ]
                    orderBy: "age desc"
                }

                query findUserByEmail(email) {
                    from: User
                    where: { email: email }
                    first: true
                }

                query promoteUser(email, newRole) {
                    from: User
                    action: "update"
                    set: { role: newRole }
                    where: { email: email }
                }

                // 2. Query set class grouping named queries callable by function name
                class UserQueries {
                    query allOrdered {
                        from: User
                        orderBy: "name asc"
                    }

                    query countByRole(role) {
                        from: User
                        action: "count"
                        where: { role: role }
                    }
                }

                // 3. Inline query instantiated as a function expression inside a component
                component DirectoryView {
                    admins = query(targetRole) {
                        from: User
                        where: { role: targetRole }
                        orderBy: "name asc"
                    }

                    everyone = query {
                        from: User
                        orderBy: "name asc"
                    }

                    mount: Container(child: Text(text: "Directory"))
                }
                """);

        AloftCompiler compiler = new AloftCompiler(aloftFile.toFile(), false);
        assertFalse(compiler.hasErrors(), () -> "Unexpected compile errors: " + compiler.getErrors());

        Path sqliteFile = tempDir.resolve("aloft-queries.sqlite");
        try (Db db = new Db(new DbConnectionSqlLiteDetails(sqliteFile.toString()))) {
            _AloftModel users = compiler.getRegister().getModel("User").buildModel(db);
            users.migrate();

            users.create(Map.of("name", "Alice", "email", "alice@aloft.dev", "role", "admin", "age", 34));
            users.create(Map.of("name", "Cara", "email", "cara@aloft.dev", "role", "admin", "age", 25));
            users.create(Map.of("name", "Dan", "email", "dan@aloft.dev", "role", "member", "age", 19));

            // 1. Execute standalone named queries by function name via global registry
            AloftQuery globalQueries = compiler.getRegister().buildQueryRegistry(db);
            AloftModelCollection seniorAdmins = (AloftModelCollection) globalQueries.call("findUsersByRole", "admin", 30);
            assertEquals(1, seniorAdmins.size());
            assertEquals("Alice", seniorAdmins.first().getString("name"));

            // Using default parameter minAge = 18
            AloftModelCollection allAdmins = globalQueries.get("findUsersByRole", "admin");
            assertEquals(2, allAdmins.size());
            assertEquals("Alice", allAdmins.get(0).getString("name")); // age 34 desc
            assertEquals("Cara", allAdmins.get(1).getString("name"));  // age 25 desc

            // Single-result query (`first: true`)
            AloftModelObject foundDan = (AloftModelObject) globalQueries.call("findUserByEmail", "dan@aloft.dev");
            assertNotNull(foundDan);
            assertEquals("Dan", foundDan.getString("name"));

            // Update query
            globalQueries.call("promoteUser", "dan@aloft.dev", "admin");
            assertEquals("admin", users.find(foundDan.getKey()).getString("role"));

            // 2. Execute queries defined in a query set class by function name
            ClassAloftObject userQueriesClass = compiler.getRegister().getClassObject("UserQueries");
            assertNotNull(userQueriesClass);
            AloftQuery querySet = userQueriesClass.buildQuerySet(compiler.getRegister(), db);
            assertEquals(3L, querySet.call("countByRole", "admin"));
            AloftModelCollection ordered = querySet.get("allOrdered");
            assertEquals(List.of("Alice", "Cara", "Dan"), ordered.pluck("name"));

            // 3. Execute inline queries extracted from component
            ComponentAloftObject dir = compiler.getRegister().getComponentObject("DirectoryView");
            assertNotNull(dir);
            assertEquals(2, dir.getQueries().size());

            _AloftQuery inlineAdmins = dir.getQuery("admins").buildQuery(compiler.getRegister(), db);
            assertEquals(3, inlineAdmins.get("admin").size());

            _AloftQuery inlineEveryone = dir.getQuery("everyone").buildQuery(compiler.getRegister(), db);
            assertEquals(3, inlineEveryone.get().size());
        }
    }

    @Test
    void rejectsInvalidModelsAndQueries(@TempDir Path tempDir) throws Exception {
        Path badModel = tempDir.resolve("BadModel.aloft");
        Files.writeString(badModel, """
                model Broken {
                    unknownProp: true
                    *name string
                }
                """);
        AloftCompiler c1 = new AloftCompiler(badModel.toFile(), false);
        assertTrue(c1.hasErrors());
        assertTrue(c1.getErrors().stream().anyMatch(e -> e.contains("Unknown property 'unknownProp'")));

        Path badQuery = tempDir.resolve("BadQuery.aloft");
        Files.writeString(badQuery, """
                query brokenQuery {
                    from: User
                    invalidClause: 123
                }
                """);
        AloftCompiler c2 = new AloftCompiler(badQuery.toFile(), false);
        assertTrue(c2.hasErrors());
        assertTrue(c2.getErrors().stream().anyMatch(e -> e.contains("Unknown property 'invalidClause'")));
    }

    @Test
    void universalClassesAutomaticallyServeNeededClassesInFrontendJavascript(@TempDir Path tempDir) throws Exception {
        Path aloftFile = tempDir.resolve("UniversalClasses.aloft");
        Files.writeString(aloftFile, """
                model Account {
                    *email string
                }

                class BaseFormatter {
                    string trimLower(value string) {
                        return value
                    }
                }

                class EmailValidator extends BaseFormatter {
                    bool isValid(email string) {
                        return isset(email) && email != ""
                    }
                }

                class BackendQueryService {
                    query allAccounts {
                        from: Account
                    }
                }

                class UnusedHelper {
                    int square(n int) {
                        return n * n
                    }
                }

                class DomFocusHelper {
                    void focusEmail() {
                        el = #email-input
                        return
                    }
                }

                component SignupForm {
                    validator = new EmailValidator()
                    mount: Container(child: Text(text: "Sign Up"))
                }
                """);

        AloftCompiler compiler = new AloftCompiler(aloftFile.toFile(), false);
        assertFalse(compiler.hasErrors(), () -> "Unexpected compile errors: " + compiler.getErrors());

        ClassAloftObject backendSvc = compiler.getRegister().getClassObject("BackendQueryService");
        assertTrue(backendSvc.hasServerOnlyCode());
        assertFalse(backendSvc.isFrontendEligible());

        ClassAloftObject domHelper = compiler.getRegister().getClassObject("DomFocusHelper");
        assertTrue(domHelper.usesFrontendFeatures());

        List<String> frontendNames = compiler.getRegister().getFrontendClasses().stream()
                .map(ClassAloftObject::getName).toList();
        assertTrue(frontendNames.contains("BaseFormatter"), "Transitive parent class must be served to frontend");
        assertTrue(frontendNames.contains("EmailValidator"), "Class referenced by component must be served to frontend");
        assertTrue(frontendNames.contains("DomFocusHelper"), "Class using #html_element DOM selector must be served to frontend");
        assertTrue(frontendNames.indexOf("BaseFormatter") < frontendNames.indexOf("EmailValidator"),
                "Parent class must precede subclass in JS bundle");
        assertFalse(frontendNames.contains("BackendQueryService"), "Server-only query class must never be served to frontend");
        assertFalse(frontendNames.contains("UnusedHelper"), "Unused universal class should not be served to frontend");

        String js = compiler.getRegister().buildFrontendClassesJs();
        assertTrue(js.contains("class BaseFormatter {"), "Expected BaseFormatter JS class:\n" + js);
        assertTrue(js.contains("class EmailValidator extends BaseFormatter {"), "Expected EmailValidator JS class:\n" + js);
        assertTrue(js.contains("document.getElementById('email-input')"), "Expected DOM element transpilation:\n" + js);
        assertFalse(js.contains("BackendQueryService"));
        assertFalse(js.contains("UnusedHelper"));

        // Removed tier modifiers must be rejected by the compiler with a clear diagnostic
        for (String removed : List.of("server", "client", "universal")) {
            Path badModifier = tempDir.resolve("Bad_" + removed + ".aloft");
            Files.writeString(badModifier, removed + " class Legacy {\n}\n");
            AloftCompiler badCompiler = new AloftCompiler(badModifier.toFile(), false);
            assertTrue(badCompiler.hasErrors(), "Expected compiler error for removed modifier '" + removed + "'");
            assertTrue(badCompiler.getErrors().stream().anyMatch(e -> e.contains("Class modifier '" + removed + "' is not supported")));
        }
    }

    @Test
    void compilesFakeProjectLoginDemoWithFrontendAndBackendUpdatesAndCallableRuntime(@TempDir Path tempDir) throws Exception {
        Path fakeProjectEntry = Path.of("fake-project/src/MyProject.aloft");
        if (!fakeProjectEntry.toFile().exists()) {
            fakeProjectEntry = Path.of("aloft-server/fake-project/src/MyProject.aloft");
        }
        AloftCompiler compiler = new AloftCompiler(fakeProjectEntry.toFile(), false);
        assertFalse(compiler.hasErrors(), () -> "Fake project compile errors: " + compiler.getErrors());

        // 1. Verify CallableClassName::callable attached to ::callable AuthApi
        CallableAloftObject authApi = compiler.getRegister().getCallable("AuthApi");
        assertNotNull(authApi);
        assertEquals(1, authApi.getAttachedFunctions().size());
        assertEquals("userSummary", authApi.getAttachedFunctions().get(0).getName());

        // 2. Verify universal class LoginValidator is served to frontend JS
        String classesJs = compiler.getRegister().buildFrontendClassesJs();
        assertTrue(classesJs.contains("class LoginValidator {"), "Expected LoginValidator in classes.js:\n" + classesJs);

        // 3. Verify automatic front-end vs back-end update classification AND real HTML rendering of LoginPage
        ComponentAloftObject loginComp = compiler.getRegister().getComponentObject("LoginComponent");
        assertNotNull(loginComp);
        String loginHtml = loginComp.getMountComponent().html(
                compiler.getProject().getTheme(),
                new io.extendedweb.aloft.lib.lang.base.ElementMapper(false, null)).getHtml();
        assertTrue(loginHtml.contains("id=\"login-email\""), "Expected login-email input in rendered HTML: " + loginHtml);
        assertTrue(loginHtml.contains("id=\"login-password\""), "Expected login-password input in rendered HTML: " + loginHtml);
        assertTrue(loginHtml.contains("data-aloft-click=\"submitLogin\""), "Expected submitLogin button binding in rendered HTML: " + loginHtml);
        assertTrue(loginHtml.contains("data-aloft-input=\"validateEmail\""), "Expected validateEmail input binding in rendered HTML: " + loginHtml);
        var updatesByName = new LinkedHashMap<String, io.extendedweb.aloft.server.compiler.compile.base.AloftFunctionContainer>();
        for (var u : loginComp.getUpdateFunctions()) updatesByName.put(u.getName(), u);

        assertTrue(updatesByName.get("validateEmail").isFrontendUpdate(), "validateEmail should be a front-end update");
        assertTrue(updatesByName.get("validatePassword").isFrontendUpdate(), "validatePassword should be a front-end update");
        assertTrue(updatesByName.get("submitLogin").isBackendUpdate(), "submitLogin touches SQLite queries so it must be a back-end update");
        assertTrue(updatesByName.get("submitRegister").isBackendUpdate(), "submitRegister touches User.create() so it must be a back-end update");

        String updatesJs = compiler.getRegister().buildUpdatesJs();
        assertTrue(updatesJs.contains("runBackendUpdate('LoginComponent', 'submitLogin'"), "Back-end update must emit server proxy:\n" + updatesJs);
        assertFalse(updatesJs.contains("findUserByEmail"), "Server query calls must never leak into client updates.js:\n" + updatesJs);
        assertTrue(updatesJs.contains("validator.isValidEmail(val)"), "Front-end update validateEmail must run directly in browser JS:\n" + updatesJs);

        // 4. Execute back-end updates & AuthApi::callable against live JFlux 1.2.1 SQLite
        Path sqliteFile = tempDir.resolve("login-demo.sqlite");
        try (Db db = new Db(new DbConnectionSqlLiteDetails(sqliteFile.toString()))) {
            var runtime = new io.extendedweb.aloft.server.compiler.runtime.AloftCallableRuntime(compiler.getRegister(), db);
            runtime.migrateAllModels();

            // Register a user with mixed-case / padded email & name — universal LoginValidator
            // mutates/normalizes them on the backend BEFORE committing to SQLite!
            Map<String, Map<String, Object>> regDom = Map.of(
                    "reg-name", Map.of("value", "  Ada Lovelace  "),
                    "reg-email", Map.of("value", "  ADA@Aloft.DEV  "),
                    "reg-password", Map.of("value", "secret123")
            );
            Map<String, Object> regRes = runtime.invokeUpdate("LoginComponent", "submitRegister", List.of(), regDom, Map.of());
            @SuppressWarnings("unchecked")
            Map<String, Object> regState = (Map<String, Object>) regRes.get("state");
            assertTrue(String.valueOf(regState.get("statusMessage")).contains("Account created for Ada Lovelace"));
            assertTrue(String.valueOf(regState.get("accountSummary")).contains("ada@aloft.dev"),
                    "Expected LoginValidator to normalize email before DB commit: " + regState);

            // Login with wrong password via back-end update submitLogin()
            Map<String, Map<String, Object>> badLoginDom = Map.of(
                    "login-email", Map.of("value", "ada@aloft.dev"),
                    "login-password", Map.of("value", "wrongpass")
            );
            Map<String, Object> badRes = runtime.invokeUpdate("LoginComponent", "submitLogin", List.of(), badLoginDom, Map.of());
            @SuppressWarnings("unchecked")
            Map<String, Object> badState = (Map<String, Object>) badRes.get("state");
            assertTrue(String.valueOf(badState.get("statusMessage")).contains("Incorrect password"),
                    "Expected 'Incorrect password', got badState=" + badState
                            + " allUsers=" + runtime.getModel("User").all().toMaps()
                            + " directQuery=" + runtime.getGlobalQueries().call("findUserByEmail", "ada@aloft.dev"));

            // Login with correct password via back-end update submitLogin()
            Map<String, Map<String, Object>> goodLoginDom = Map.of(
                    "login-email", Map.of("value", "ada@aloft.dev"),
                    "login-password", Map.of("value", "secret123")
            );
            Map<String, Object> goodRes = runtime.invokeUpdate("LoginComponent", "submitLogin", List.of(), goodLoginDom, Map.of());
            @SuppressWarnings("unchecked")
            Map<String, Object> goodState = (Map<String, Object>) goodRes.get("state");
            assertTrue(String.valueOf(goodState.get("statusMessage")).contains("Welcome back, Ada Lovelace!"));
            assertEquals("Ada Lovelace (member)", goodState.get("sessionBadge"));

            // Invoke AuthApi::callable userSummary(email) and confirm hidden password is omitted from JSON
            String summaryJson = runtime.invokeJson("AuthApi", "userSummary", List.of("ada@aloft.dev"));
            assertTrue(summaryJson.contains("\"ok\":true"), "Expected ok:true in summary JSON: " + summaryJson);
            assertTrue(summaryJson.contains("Ada Lovelace"));
            assertFalse(summaryJson.contains("secret123"), "Hidden password must NEVER appear in AuthApi::callable JSON: " + summaryJson);
        }

        // 5. Verify update functions are strictly void (returning a value must fail compilation)
        Path badUpdate = tempDir.resolve("BadUpdate.aloft");
        Files.writeString(badUpdate, """
                component BadUpdateComp {
                    status string = ""
                    mount: Text(text: "Hi")
                    update invalidReturn() {
                        return "not allowed"
                    }
                }
                """);
        AloftCompiler badUpdCompiler = new AloftCompiler(badUpdate.toFile(), false);
        assertTrue(badUpdCompiler.hasErrors(), "Void update function returning a value must fail compilation");
        assertTrue(badUpdCompiler.getErrors().stream().anyMatch(e -> e.contains("is void and cannot return a value")));
    }
}
