package io.extendedweb.aloft.server.grammar.antlr;

import org.antlr.v4.runtime.*;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AloftGrammarTest {

    private record ParseResult(AloftParser parser, AloftParser.RContext tree, List<String> errors) { }

    private static ParseResult parse(String source) {
        return parseStream(CharStreams.fromString(source));
    }

    private static ParseResult parseFile(String relativePath) throws Exception {
        Path p = Path.of(relativePath);
        if (!p.toFile().exists()) {
            p = Path.of("aloft-server").resolve(relativePath);
        }
        return parseStream(CharStreams.fromPath(p));
    }

    private static ParseResult parseStream(CharStream input) {
        List<String> errors = new ArrayList<>();
        BaseErrorListener listener = new BaseErrorListener() {
            @Override
            public void syntaxError(Recognizer<?, ?> r, Object sym, int line, int col, String msg, RecognitionException e) {
                errors.add("L" + line + ":" + col + " " + msg);
            }
        };
        AloftLexer lexer = new AloftLexer(input);
        lexer.removeErrorListeners();
        lexer.addErrorListener(listener);
        CommonTokenStream tokens = new CommonTokenStream(lexer);
        AloftParser parser = new AloftParser(tokens);
        parser.removeErrorListeners();
        parser.addErrorListener(listener);
        AloftParser.RContext tree = parser.r();
        return new ParseResult(parser, tree, errors);
    }

    @Test
    void parsesAllFakeProjectFilesCleanly() throws Exception {
        String[] files = {
                "fake-project/src/MyProject.aloft",
                "fake-project/src/MyRoutes.aloft",
                "fake-project/src/MyHomePage.aloft",
                "fake-project/src/MyHomeComponent.aloft"
        };
        for (String file : files) {
            ParseResult res = parseFile(file);
            assertTrue(res.errors().isEmpty(), () -> file + " had errors: " + res.errors());
        }
    }

    @Test
    void parsesKeywordsAsTrueTokensNotShadowedByIdentifier() {
        String src = """
                component Sample {
                    *title string
                    count number = 0
                    enabled bool = true
                    ::(secret1, secret2) string = "hidden"

                    void (helper)() {
                        if (count == 0 && !enabled) {
                            return
                        }
                    }
                }
                """;
        ParseResult res = parse(src);
        assertTrue(res.errors().isEmpty(), () -> "Errors: " + res.errors());

        AloftParser.ComponentContext comp = res.tree().syntax(0).component();
        assertNotNull(comp);
        // Verify `string` is lexed as STRING_TYPE (inside var_type_keyword), NOT as var_name!
        AloftParser.Declare_variableContext titleDecl = comp.curly_block().syntax(0).declare_variable();
        assertNotNull(titleDecl.variable().var_type().var_type_base().var_type_keyword().STRING_TYPE());
        assertNull(titleDecl.variable().var_type().var_type_base().var_name());
    }

    @Test
    void parsesUniversalAndCallableClassesAndRejectsRemovedTierModifiers() {
        String src = """
                class AuthService {
                    ::secret string = "top"
                    (token) string get set

                    create AuthService(secret) {
                        this.secret = secret
                    }

                    bool verify(candidate string) {
                        return candidate === this.secret
                    }
                }

                class DomHelper {
                    void focus(#input-email) {
                        return
                    }
                }

                class Validator {
                    bool isEmail(value string) {
                        return isset(value) && value != ""
                    }
                }

                ::callable UserApi {
                    callable getProfile(id string) {
                        return { id: id, active: true }
                    }
                }
                """;
        ParseResult res = parse(src);
        assertTrue(res.errors().isEmpty(), () -> "Errors: " + res.errors());
        assertEquals(4, res.tree().syntax().size());
        assertNotNull(res.tree().syntax(0).class_decl());
        assertNotNull(res.tree().syntax(1).class_decl());
        assertNotNull(res.tree().syntax(2).class_decl());
        assertNotNull(res.tree().syntax(3).callable());
        assertNotNull(res.tree().syntax(3).callable().CALLABLE_DECL_KEYWORD());
        assertEquals("UserApi", res.tree().syntax(3).callable().callable_name().getText());

        // Verify server/client/universal are no longer class modifiers (cannot parse as a single class_decl)
        ParseResult oldServer = parse("server class OldServer { }");
        assertTrue(oldServer.tree().syntax().size() != 1 || oldServer.tree().syntax(0).class_decl() == null,
                "server must not parse as a class_decl modifier");
        ParseResult oldClient = parse("client class OldClient { }");
        assertTrue(oldClient.tree().syntax().size() != 1 || oldClient.tree().syntax(0).class_decl() == null,
                "client must not parse as a class_decl modifier");
        ParseResult oldUniversal = parse("universal class OldUniversal { }");
        assertTrue(oldUniversal.tree().syntax().size() != 1 || oldUniversal.tree().syntax(0).class_decl() == null,
                "universal must not parse as a class_decl modifier");
    }

    @Test
    void parsesCallableEndpointsAndCallableReturnFunctionsInPagesAndComponents() {
        String src = """
                callable api/user through auth, rateLimit {
                    resource: /api/user/:id
                    using: User
                    method: get

                    main(...params) {
                        return { ok: true, count: 1 }
                    }
                }

                ::page Dashboard through sessionCheck {
                    title: "Dashboard"
                    child: UserCard(userId: "42")

                    callable loadInitialData(userId) {
                        return { userId: userId, role: "admin" }
                    }

                    UserApi::callable getProfile(userId string) {
                        return { userId: userId, public: true }
                    }

                    update refresh(userId) {
                        data = this.loadInitialData(userId)
                        this.title = data.role
                    }
                }
                """;
        ParseResult res = parse(src);
        assertTrue(res.errors().isEmpty(), () -> "Errors: " + res.errors());
        assertNotNull(res.tree().syntax(0).callable());
        assertNotNull(res.tree().syntax(1).page());
        AloftParser.FunctionContext internalCallable = res.tree().syntax(1).page().curly_block().syntax(2).function();
        assertNotNull(internalCallable);
        assertNotNull(internalCallable.function_declaration().function_types().callable_return_type());
        assertNull(internalCallable.function_declaration().function_types().callable_return_type().var_name());

        AloftParser.FunctionContext attachedCallable = res.tree().syntax(1).page().curly_block().syntax(3).function();
        assertNotNull(attachedCallable);
        assertNotNull(attachedCallable.function_declaration().function_types().callable_return_type());
        assertEquals("UserApi", attachedCallable.function_declaration().function_types().callable_return_type().var_name().getText());
        assertEquals("getProfile", attachedCallable.function_declaration().name_declaration().getText());
    }

    @Test
    void parsesRoutesWithMiddlewareParametersAndExtensibleModuleBlocks() {
        String src = """
                ::routes apiRoutes through cors, rateLimit {
                    HomePage: /
                    UserDetail: /users/:id
                    OrgFile: /orgs/{orgId}/files/*
                }

                ::ws LiveUpdates through sessionAuth {
                    path: /ws/live
                    heartbeat: 30
                }

                ::secapi VaultApi through mTlsCheck {
                    path: /secapi/vault
                    suite: "ml-kem-768"
                }
                """;
        ParseResult res = parse(src);
        assertTrue(res.errors().isEmpty(), () -> "Errors: " + res.errors());
        assertNotNull(res.tree().syntax(0).routes());
        assertNotNull(res.tree().syntax(1).extension_block());
        assertEquals("ws", res.tree().syntax(1).extension_block().var_name(0).getText());
        assertNotNull(res.tree().syntax(2).extension_block());
        assertEquals("secapi", res.tree().syntax(2).extension_block().var_name(0).getText());
    }

    @Test
    void parsesModelsQueriesAndControlFlowWithProperExpressionPrecedence() {
        String src = """
                model User@primary {
                    *firstName first_name string
                    *lastName last_name string
                    createdAt time("yyyy-MM-dd")

                    string fullName() {
                        return this.firstName + " " + this.lastName
                    }

                    void emptyMethod() {
                    }
                }

                query getUser(user_id) {
                    select: *
                    from: users
                    where: id == user_id && active != false
                    using: User
                }

                component Counter is layout {
                    count number = 0
                    ratio decimal = 3.14

                    update compute(a, b, ...rest) {
                        x = a + b * 2 - 1 / 2
                        y = (x > 10 && x <= 100) ? x : 0
                        count += 1
                        count++

                        if (count == 1) {
                            goto /next-page
                        } else if (count == 2) {
                            return null
                        } else {
                            repeat through rest as item {
                                if (empty(item)) {
                                    continue
                                }
                                break
                            }
                        }

                        repeat until i < 55 from 0 {
                            i++
                        }

                        repeat while count > 0 {
                            count--
                        }

                        switch (count) {
                            case 0:
                                return "zero"
                            case isset:
                                return "set"
                            default:
                                return "other"
                        }
                    }
                }
                """;
        ParseResult res = parse(src);
        assertTrue(res.errors().isEmpty(), () -> "Errors: " + res.errors());

        // Verify multiplication binds tighter than addition in `a + b * 2 - 1 / 2`
        AloftParser.ComponentContext comp = res.tree().syntax(2).component();
        AloftParser.UpdateContext upd = comp.curly_block().syntax(2).update();
        AloftParser.Assign_variableContext assignX = upd.function_curly_block().function_syntax(0).assign_variable();
        assertInstanceOf(AloftParser.AdditiveExprContext.class, assignX.expression());
    }

    @Test
    void rejectsMalformedAloftSyntax() {
        ParseResult unclosed = parse("component Broken { *text string");
        assertFalse(unclosed.errors().isEmpty(), "Unclosed block must fail parsing");

        ParseResult badString = parse("::page Bad { title: \"mismatched' }");
        assertFalse(badString.errors().isEmpty(), "Mismatched string quotes must fail parsing");

        ParseResult reservedDefault = parse("component default { *text string }");
        assertFalse(reservedDefault.errors().isEmpty(), "'default' is a reserved keyword and cannot be a component name");
    }
}
