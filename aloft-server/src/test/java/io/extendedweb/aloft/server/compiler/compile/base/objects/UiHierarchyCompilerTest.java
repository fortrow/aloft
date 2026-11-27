package io.extendedweb.aloft.server.compiler.compile.base.objects;

import io.extendedweb.aloft.lib.AloftElementActions;
import io.extendedweb.aloft.lib.AloftElementImpl;
import io.extendedweb.aloft.lib.AloftElementListeners;
import io.extendedweb.aloft.lib.DefaultModule;
import io.extendedweb.aloft.lib._AloftElement;
import io.extendedweb.aloft.lib._AloftPage;
import io.extendedweb.aloft.lib._AloftProject;
import io.extendedweb.aloft.lib.http.supporting.Route;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.elements.types.*;
import io.extendedweb.aloft.server.compiler.compile.base.AloftCompiler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class UiHierarchyCompilerTest {

    @Test
    void defaultThemeStyleModuleCoversAllElementsWithAloftOsUiClasses() {
        DefaultModule module = new DefaultModule();
        assertEquals("1.0.0", DefaultModule.ALOFT_UI_VERSION);
        assertEquals("/default-ui/aloft-ui.css", module.getCssResourcePath());
        assertEquals("/default-ui/aloft-themes.css", module.getThemesCssResourcePath());
        assertEquals("/default-ui/aloft-ui.js", module.getJsResourcePath());
        assertEquals("/fonts/default.css", module.getFontCssResourcePath());
        assertEquals(84, module.getElements().size());

        Class<?>[] allElements = {
                AlertAloftElement.class, AudioPlayerAloftElement.class, BadgeAloftElement.class,
                ButtonAloftElement.class, CardAloftElement.class, CenteredAloftElement.class,
                CodeBlockAloftElement.class, CodeLineAloftElement.class, ColumnAloftElement.class,
                ContainerAloftElement.class, DropDownAloftElement.class, ExpandToAloftElement.class,
                FilledAloftElement.class, FooterAloftElement.class, FrontAloftElement.class,
                GridAloftElement.class, HeaderAloftElement.class, HeroAloftElement.class,
                IconAloftElement.class, IconButtonAloftElement.class, ImageAloftElement.class,
                InputAloftElement.class, LinkAloftElement.class, NavBarAloftElement.class,
                PageLoaderAloftElement.class, ProgressIndicatorAloftElement.class, RowAloftElement.class,
                ScratchpadAloftElement.class, SectionAloftElement.class, StatAloftElement.class,
                StatGroupAloftElement.class, TableAloftElement.class, TextAloftElement.class,
                TextListAloftElement.class, ThemeToggleAloftElement.class, VectorAloftElement.class,
                VideoAloftElement.class,
                // Phase 2 Aloft OS UI elements
                NavigationViewAloftElement.class, TitleBarAloftElement.class, CommandBarAloftElement.class,
                SegmentedControlAloftElement.class, SwitchAloftElement.class, CheckboxAloftElement.class,
                SliderAloftElement.class, NumberBoxAloftElement.class, AccordionAloftElement.class,
                TreeViewAloftElement.class, DataListAloftElement.class, DialogAloftElement.class,
                SheetAloftElement.class, PopoverAloftElement.class, MenuAloftElement.class,
                TabsAloftElement.class, TabBarAloftElement.class, BreadcrumbBarAloftElement.class,
                AvatarAloftElement.class, KbdAloftElement.class, GaugeAloftElement.class,
                RatingAloftElement.class, SkeletonAloftElement.class,
                // Phase 3 Composite OS Components
                SplitButtonAloftElement.class, DropDownButtonAloftElement.class, AutoSuggestBoxAloftElement.class,
                DatePickerAloftElement.class, ColorPickerAloftElement.class, FormAloftElement.class,
                AlertDialogAloftElement.class, TeachingTipAloftElement.class, HoverCardAloftElement.class,
                ToastAloftElement.class, RichTextAreaAloftElement.class
        };
        for (Class<?> elClass : allElements) {
            assertNotNull(module.get(elClass), () -> "Missing DefaultModule entry for " + elClass.getSimpleName());
        }

        // Verify Aloft OS UI flat-selector CSS & progressive JS resources exist on classpath
        assertNotNull(getClass().getResource(DefaultModule.DEFAULT_UI_CSS));
        assertNotNull(getClass().getResource(DefaultModule.DEFAULT_UI_THEMES_CSS));
        assertNotNull(getClass().getResource(DefaultModule.DEFAULT_UI_JS));
        assertNotNull(getClass().getResource(DefaultModule.DEFAULT_FONT_CSS));
        try (var in = getClass().getResourceAsStream(DefaultModule.DEFAULT_UI_CSS)) {
            assertNotNull(in);
            String header = new String(in.readNBytes(128));
            assertTrue(header.contains("Aloft OS UI v1.0.0"), "Expected Aloft OS UI v1.0.0 CSS header, got: " + header);
        } catch (Exception e) {
            fail(e);
        }
    }

    @Test
    void compilesThemeElementComponentPageAndProjectEndToEnd(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("Themes.aloft"), """
                theme BaseTheme {
                    primary: "#1e40af"
                    secondary: "#64748b"
                    font: "Inter, sans-serif"
                    icons: default
                    vars: {
                        "card-radius": "12px"
                    }
                    defaults: {
                        Button: {
                            color: "#1e40af"
                        }
                    }
                }

                theme BrandTheme extends BaseTheme {
                    colors: {
                        primary: "#0f766e",
                        surface: "#f8fafc"
                    }
                    vars: {
                        "header-height": "64px"
                    }
                }
                """);

        Files.writeString(tempDir.resolve("Elements.aloft"), """
                element PrimaryInput {
                    *placeholder string
                    label string

                    tag: "input"
                    classes: ["input", "input-bordered", "w-full"]
                    subclasses: ["primary"]
                    attrs: {
                        type: "text"
                    }
                    style: {
                        "border-radius": "8px"
                    }
                    actions: ["focus", "blur", "clear"]
                    listeners: ["on_input", "on_change"]
                }

                element EmailInput extends PrimaryInput {
                    attrs: {
                        type: "email"
                    }
                }
                """);

        Files.writeString(tempDir.resolve("Api.aloft"), """
                ::callable AccountApi {
                    callable status() {
                        return { ok: true }
                    }
                }
                """);

        Files.writeString(tempDir.resolve("Components.aloft"), """
                source ./Elements.aloft
                source ./Api.aloft

                component AppShell is layout {
                    *title string
                    root: Centered(
                        child: Text(text: "Shell")
                    )
                }

                component LoginCard {
                    *heading string
                    errorMessage string

                    mount: Centered(
                        child: EmailInput(placeholder: "you@example.com")
                    )

                    slot renderError(msg) {
                        this.errorMessage = msg
                    }

                    update onSubmit(email) {
                        this.heading = email
                    }

                    AccountApi::callable submitLogin(email) {
                        return { sent: true }
                    }
                }
                """);

        Files.writeString(tempDir.resolve("HomePage.aloft"), """
                source ./Themes.aloft
                source ./Components.aloft

                ::page LoginPage through csrf {
                    title: "Sign In"
                    favicon: ^/assets/favicon.ico
                    theme: BrandTheme
                    layout: AppShell
                    description: "Authenticate to Acme"
                    meta: {
                        robots: "noindex"
                    }
                    child: LoginCard(heading: "Welcome Back")

                    AccountApi::callable loadSession() {
                        return { authenticated: false }
                    }
                }
                """);

        Files.writeString(tempDir.resolve("Routes.aloft"), """
                source ./HomePage.aloft
                ::routes default through securityHeaders {
                    LoginPage: /login
                }
                """);

        Path entry = tempDir.resolve("Project.aloft");
        Files.writeString(entry, """
                source ./Themes.aloft
                source ./Routes.aloft

                ::project BrandPortal {
                    name: "Brand Portal"
                    theme: BrandTheme
                    routes: default
                }
                """);

        AloftCompiler compiler = new AloftCompiler(entry.toFile(), false);
        assertFalse(compiler.hasErrors(), () -> "Unexpected compile errors: " + compiler.getErrors());

        // 1. Theme verification (including inheritance + OKLCH DaisyUI root CSS)
        ThemeAloftObject brandThemeObj = compiler.getRegister().getTheme("BrandTheme");
        assertNotNull(brandThemeObj);
        assertEquals("BaseTheme", brandThemeObj.getExtendsThemeName());
        assertEquals("#0f766e", brandThemeObj.getPrimaryHex());
        assertEquals("#64748b", brandThemeObj.getSecondaryHex());
        assertEquals("Inter, sans-serif", brandThemeObj.getFontFamily());
        assertEquals("12px", brandThemeObj.getCustomVars().get("card-radius"));
        assertEquals("64px", brandThemeObj.getCustomVars().get("header-height"));

        AloftTheme runtimeTheme = brandThemeObj.buildTheme();
        assertNotNull(runtimeTheme.color("primary"));
        assertNotNull(runtimeTheme.color("surface"));
        assertEquals("#1e40af", runtimeTheme.getElementDefaults("Button").get("color"));
        String rootCss = runtimeTheme.getRootCss();
        assertTrue(rootCss.contains("--color-primary: oklch("), "Expected DaisyUI 5 OKLCH --color-primary variable in root CSS: " + rootCss);
        assertTrue(rootCss.contains("--card-radius: 12px;"));

        // 2. Element verification (including AloftElementImpl contract & inheritance)
        ElementAloftObject emailInput = compiler.getRegister().getElement("EmailInput");
        assertNotNull(emailInput);
        assertEquals("PrimaryInput", emailInput.getExtendsElementName());
        assertEquals("input", emailInput.getTag());
        assertEquals("email", emailInput.getAttributes().get("type"));
        assertEquals(List.of("input", "input-bordered", "w-full"), emailInput.getCssClasses());
        assertEquals(List.of(AloftElementActions.FOCUS, AloftElementActions.BLUR, AloftElementActions.CLEAR), emailInput.getActions());
        assertEquals(List.of(AloftElementListeners.ON_INPUT, AloftElementListeners.ON_CHANGE), emailInput.getListeners());

        _AloftElement builtEl = emailInput.buildElement();
        assertInstanceOf(AloftElementImpl.class, builtEl);
        assertEquals(3, builtEl.elementActions().length);
        assertEquals(2, builtEl.elementListeners().length);
        assertNotNull(builtEl.valueUid());
        assertFalse(builtEl.valueUid().isBlank());
        assertInstanceOf(AloftElementImpl.class, emailInput.getRuntimeElement());

        // 3. Component verification (layout, slots, updates, callable::CallableName auto-attachment)
        ComponentAloftObject shell = compiler.getRegister().getComponentObject("AppShell");
        assertNotNull(shell);
        assertTrue(shell.isLayout());

        ComponentAloftObject loginCard = compiler.getRegister().getComponentObject("LoginCard");
        assertNotNull(loginCard);
        assertFalse(loginCard.isLayout());
        assertNotNull(loginCard.getMountComponent());
        assertEquals(1, loginCard.getSlotFunctions().size());
        assertEquals(1, loginCard.getUpdateFunctions().size());
        assertEquals(1, loginCard.getCallableFunctions().size());
        assertEquals("AccountApi", loginCard.getCallableFunctions().get(0).getCallableTarget());

        // 4. Page verification (metadata, theme, layout, middleware merge, callable::AccountApi)
        PageAloftObject loginPage = compiler.getRegister().getPage("LoginPage");
        assertNotNull(loginPage);
        assertEquals("Sign In", loginPage.getTitle());
        assertEquals("^/assets/favicon.ico", loginPage.getFavicon());
        assertEquals("BrandTheme", loginPage.getThemeName());
        assertEquals("AppShell", loginPage.getLayoutName());
        assertEquals(Map.of("description", "Authenticate to Acme", "robots", "noindex"), loginPage.getMeta());
        assertEquals(List.of("csrf"), loginPage.getMiddlewareNames());
        assertNotNull(loginPage.getMountComponent());

        // Verify both component + page AccountApi::callable functions auto-attached to ::callable AccountApi
        CallableAloftObject accountApi = compiler.getRegister().getCallable("AccountApi");
        assertNotNull(accountApi);
        assertEquals(2, accountApi.getAttachedFunctions().size());

        // Verify runtime _AloftProject has resolved theme & route with merged middleware + real _AloftPage
        _AloftProject runtimeProject = compiler.getProject();
        assertNotNull(runtimeProject);
        assertNotNull(runtimeProject.getTheme());
        assertEquals("BrandTheme", runtimeProject.getTheme().getName());

        Route loginRoute = compiler.getProjectObject().buildRouteCache().lookup("/login", "GET");
        assertNotNull(loginRoute);
        assertEquals(List.of("securityHeaders", "csrf"), loginRoute.getMiddlewareNames());
        assertInstanceOf(_AloftPage.class, loginRoute.getInstantiated());
        _AloftPage runtimePage = (_AloftPage) loginRoute.getInstantiated();
        assertNotNull(runtimePage);
        assertEquals("Sign In", runtimePage.getTitle());
        assertEquals("/login", runtimePage.getPath());
        assertEquals("BrandTheme", runtimePage.getThemeName());
        assertEquals("AppShell", runtimePage.getLayoutName());
    }

    @Test
    void rejectsInvalidThemesElementsComponentsAndPages(@TempDir Path tempDir) throws Exception {
        // 1. Invalid hex color in theme
        Path badTheme = tempDir.resolve("BadTheme.aloft");
        Files.writeString(badTheme, """
                theme BadTheme {
                    primary: "not-a-color"
                }
                """);
        AloftCompiler c1 = new AloftCompiler(badTheme.toFile(), false);
        assertTrue(c1.hasErrors());
        assertTrue(c1.getErrors().stream().anyMatch(e -> e.contains("valid hex color")));

        // 2. Element extending unknown element
        Path badEl = tempDir.resolve("BadEl.aloft");
        Files.writeString(badEl, """
                element Orphan extends MissingBase {
                    tag: "div"
                }
                """);
        AloftCompiler c2 = new AloftCompiler(badEl.toFile(), false);
        assertTrue(c2.hasErrors());
        assertTrue(c2.getErrors().stream().anyMatch(e -> e.contains("MissingBase")));

        // 3. Component missing required *prop on child element
        Path missingReq = tempDir.resolve("MissingReq.aloft");
        Files.writeString(missingReq, """
                element RequiredBox {
                    *label string
                    tag: "div"
                }
                component BadUse {
                    mount: RequiredBox()
                }
                """);
        AloftCompiler c3 = new AloftCompiler(missingReq.toFile(), false);
        assertTrue(c3.hasErrors());
        assertTrue(c3.getErrors().stream().anyMatch(e -> e.contains("Missing required property 'label'")));

        // 4. Page referencing unknown layout
        Path badPage = tempDir.resolve("BadPage.aloft");
        Files.writeString(badPage, """
                ::page BrokenPage {
                    title: "Broken"
                    layout: GhostLayout
                }
                """);
        AloftCompiler c4 = new AloftCompiler(badPage.toFile(), false);
        assertTrue(c4.hasErrors());
        assertTrue(c4.getErrors().stream().anyMatch(e -> e.contains("GhostLayout")));
    }

    @Test
    void compilesDarkModeThemeAndCookieThemeToggleElement(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("DarkMode.aloft");
        Files.writeString(file, """
                theme AdaptiveTheme {
                    primary: "#2563eb"
                    defaultMode: "light"
                    cookieName: "my_theme_pref"
                    dark: {
                        primary: "#60a5fa",
                        base100: "#0f172a"
                    }
                    darkVars: {
                        "card-shadow": "none"
                    }
                }

                component ThemeHeader {
                    mount: NavBar(
                        brand: "Aloft",
                        end: ThemeToggle(variant: "toggle", size: "sm", cookie: "my_theme_pref")
                    )
                }
                """);

        AloftCompiler compiler = new AloftCompiler(file.toFile(), false);
        assertFalse(compiler.hasErrors(), () -> "Unexpected compile errors: " + compiler.getErrors());

        AloftTheme theme = compiler.getRegister().getTheme("AdaptiveTheme").buildTheme();
        assertTrue(theme.isDarkModeEnabled());
        assertEquals("light", theme.getDefaultMode());
        assertEquals("my_theme_pref", theme.getCookieName());

        String css = theme.getRootCss();
        assertTrue(css.contains(":root, [data-theme=\"light\"]"), "Expected light selector in CSS: " + css);
        assertTrue(css.contains("[data-theme=\"dark\"]"), "Expected dark mode block in CSS: " + css);
        assertTrue(css.contains("color-scheme: dark;"));
        assertTrue(css.contains("--color-base-100: oklch("));
        assertTrue(css.contains("--card-shadow: none;"));

        ComponentAloftObject header = compiler.getRegister().getComponentObject("ThemeHeader");
        assertNotNull(header);
        String html = header.getMountComponent().html(theme, new io.extendedweb.aloft.lib.lang.base.ElementMapper(false, null)).getHtml();
        assertTrue(html.contains("data-aloft-theme-control=\"toggle\""), "Expected toggle control in HTML: " + html);
        assertTrue(html.contains("data-aloft-theme-cookie=\"my_theme_pref\""), "Expected cookie attribute in HTML: " + html);
        assertTrue(html.contains("switch"), "Expected Aloft OS UI switch class in HTML: " + html);
    }
}
