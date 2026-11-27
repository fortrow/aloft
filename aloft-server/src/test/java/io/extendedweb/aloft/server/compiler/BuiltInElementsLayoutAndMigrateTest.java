package io.extendedweb.aloft.server.compiler;

import com.fortrow.jflux.db.Db;
import com.fortrow.jflux.db.connectors.details.DbConnectionSqlLiteDetails;
import io.extendedweb.aloft.lib._AloftModel;
import io.extendedweb.aloft.lib._AloftPage;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.server.compiler.compile.base.AloftCompiler;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ModelAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.objects.PageAloftObject;
import io.extendedweb.aloft.server.run.cli.commands.base.Keywords;
import io.extendedweb.aloft.server.run.cli.commands.keywords.Migrate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BuiltInElementsLayoutAndMigrateTest {

    @Test
    void allTwelveNewlyCompletedBuiltInElementsCompileAndRender(@TempDir Path tempDir) throws Exception {
        Path aloftFile = tempDir.resolve("ElementsShowcase.aloft");
        Files.writeString(aloftFile, """
                component ShowcaseComp {
                    mount: Container(variant: "page", children: [
                        DropDown(id: "role-select", label: "Role", placeholder: "Select role", options: ["admin:Admin", "member:Member"], value: "member", variant: "primary", size: "sm", helpText: "Choose access level"),
                        IconButton(id: "close-btn", icon: "✕", label: "Close", variant: "ghost", shape: "circle"),
                        Vector(id: "star-svg", viewBox: "0 0 24 24", width: "24", height: "24", path: "M12 2L15 9H22L16 14L18 21L12 17L6 21L8 14L2 9H9L12 2Z", title: "Star"),
                        Image(id: "hero-img", src: "/images/logo.png", alt: "Aloft Logo", width: "120", height: "120", variant: "rounded shadow", loading: "lazy", caption: "Aloft"),
                        Table(id: "users-tbl", caption: "Active Users", headers: ["Name", "Role"], rows: [["Alice", "Admin"], ["Bob", "Member"]], variant: "zebra", size: "sm"),
                        TextList(id: "nav-list", title: "Features", items: ["Web", "iOS Swift", "Android Java"], variant: "menu horizontal", size: "sm"),
                        ProgressIndicator(id: "upload-bar", value: "65", max: "100", label: "Upload progress", variant: "primary"),
                        PageLoader(id: "spinner-1", text: "Loading...", variant: "dots", size: "lg", hidden: true),
                        AudioPlayer(id: "podcast-1", src: "/media/intro.mp3", title: "Intro Track", preload: "metadata"),
                        Video(id: "demo-vid", src: "/media/demo.mp4", poster: "/media/poster.jpg", width: "640", height: "360", muted: true, playsInline: true),
                        Scratchpad(id: "sig-pad", title: "Signature", width: "500", height: "180", strokeColor: "#2563eb", strokeWidth: "3"),
                        Front(id: "modal-overlay", backdrop: true, hidden: true, child: Text(text: "Overlay content"))
                    ])
                }

                ::page ShowcasePage {
                    title: "Elements Showcase"
                    child: ShowcaseComp()
                }
                """);

        AloftCompiler compiler = new AloftCompiler(tempDir.toString(), false);
        assertFalse(compiler.hasErrors(), () -> "Expected zero compile errors, got: " + compiler.getErrors());

        PageAloftObject pageObj = compiler.getRegister().getPage("ShowcasePage");
        assertNotNull(pageObj);
        AloftTheme theme = new AloftTheme();
        theme.setUsesDefaultTheme();
        HtmlElement rendered = pageObj.getCompilerPage("/showcase").root().html(theme, null);
        assertNotNull(rendered);
        String html = rendered.getHtml();

        // DropDown
        assertTrue(html.contains("<select"), "DropDown should render <select>");
        assertTrue(html.contains("color-accent"), "DropDown should apply Aloft OS UI color-accent subclass");
        assertTrue(html.contains("value=\"admin\""), "DropDown should render value:label options");
        assertTrue(html.contains("selected=\"selected\""), "DropDown should preselect matching value");

        // IconButton
        assertTrue(html.contains("btn-icon") && html.contains("btn-circle"), "IconButton should apply Aloft OS UI btn classes");
        assertTrue(html.contains("aria-label=\"Close\""), "IconButton should emit aria-label");

        // Vector
        assertTrue(html.contains("<svg") && html.contains("viewBox=\"0 0 24 24\""), "Vector should render inline SVG");
        assertTrue(html.contains("<path") && html.contains("M12 2L15"), "Vector should render <path d=...>");

        // Image
        assertTrue(html.contains("<img") && html.contains("src=\"/images/logo.png\""), "Image should render <img>");
        assertTrue(html.contains("<figcaption") && html.contains("Aloft"), "Image with caption should render figure/figcaption");

        // Table
        assertTrue(html.contains("table-wrap") && html.contains("<thead") && html.contains("<th"), "Table should render Aloft OS UI table with headers");
        assertTrue(html.contains("Alice") && html.contains("Bob"), "Table should render row cells");

        // TextList
        assertTrue(html.contains("iOS Swift"), "TextList should render list items");

        // ProgressIndicator
        assertTrue(html.contains("<progress") && html.contains("color-accent") && html.contains("value=\"65\""), "ProgressIndicator should render <progress>");

        // PageLoader
        assertTrue(html.contains("spinner") && html.contains("Loading..."), "PageLoader should render Aloft OS UI spinner");

        // AudioPlayer
        assertTrue(html.contains("<audio") && html.contains("src=\"/media/intro.mp3\"") && html.contains("Intro Track"), "AudioPlayer should render <audio>");

        // Video
        assertTrue(html.contains("<video") && html.contains("src=\"/media/demo.mp4\"") && html.contains("playsinline=\"playsinline\""), "Video should render <video>");

        // Scratchpad
        assertTrue(html.contains("<canvas") && html.contains("data-stroke-color=\"#2563eb\""), "Scratchpad should render <canvas>");

        // Front
        assertTrue(html.contains("dialog-backdrop") && html.contains("Overlay content"), "Front should render overlay backdrop and child");
    }

    @Test
    void pageLayoutWrapsChildIntoExplicitSlotAndSupportsFallback(@TempDir Path tempDir) throws Exception {
        Path aloftFile = tempDir.resolve("LayoutDemo.aloft");
        Files.writeString(aloftFile, """
                component AppShell is layout {
                    mount: Container(id: "shell-root", variant: "page", children: [
                        NavBar(brand: "AloftShell"),
                        Slot(),
                        Footer(text: "ShellFooter")
                    ])
                }

                component FallbackShell is layout {
                    mount: Container(id: "fallback-root", children: [
                        Header(text: "TopBanner")
                    ])
                }

                component DashboardBody {
                    mount: Section(id: "dash-body", child: Text(text: "Dashboard Metrics"))
                }

                ::page SlottedPage {
                    title: "Slotted"
                    layout: AppShell
                    child: DashboardBody()
                }

                ::page FallbackPage {
                    title: "Fallback"
                    layout: FallbackShell
                    child: DashboardBody()
                }
                """);

        AloftCompiler compiler = new AloftCompiler(tempDir.toString(), false);
        assertFalse(compiler.hasErrors(), () -> "Expected zero compile errors, got: " + compiler.getErrors());

        AloftTheme theme = new AloftTheme();

        // Explicit Slot(): DashboardBody should be injected BETWEEN NavBar and Footer (slot placeholder removed)
        _AloftPage slotted = compiler.getRegister().getPage("SlottedPage").getCompilerPage("/slotted");
        String slottedHtml = slotted.root().html(theme, null).getHtml();
        assertFalse(slottedHtml.contains("data-aloft-slot"), "Slot placeholder should be replaced by page child");
        int navIdx = slottedHtml.indexOf("AloftShell");
        int bodyIdx = slottedHtml.indexOf("Dashboard Metrics");
        int footerIdx = slottedHtml.indexOf("ShellFooter");
        assertTrue(navIdx >= 0 && bodyIdx > navIdx && footerIdx > bodyIdx,
                "Expected NavBar < DashboardBody < Footer order in: " + slottedHtml);

        // Fallback layout without Slot(): DashboardBody should be appended inside layout root
        _AloftPage fallback = compiler.getRegister().getPage("FallbackPage").getCompilerPage("/fallback");
        String fallbackHtml = fallback.root().html(theme, null).getHtml();
        int bannerIdx = fallbackHtml.indexOf("TopBanner");
        int fbBodyIdx = fallbackHtml.indexOf("Dashboard Metrics");
        assertTrue(bannerIdx >= 0 && fbBodyIdx > bannerIdx,
                "Expected fallback layout to append page child after layout children");
    }

    @Test
    void migrateCliCommandCreatesTablesViaJFluxAndRegistersKeywordsFlags(@TempDir Path tempDir) throws Exception {
        // Verify Keywords registration and Class[] flag matching fix
        assertTrue(Keywords.exists("migrate"), "migrate command should be registered in Keywords");
        assertTrue(Keywords.flagExists("migrate", "--config"), "migrate should accept --config");
        assertTrue(Keywords.flagExists("migrate", "--src"), "migrate should accept --src");
        assertTrue(Keywords.flagExists("debug", "--config"), "debug should still accept --config");
        assertTrue(Keywords.flagExists("debug", "--src"), "debug should still accept --src");

        Path srcDir = tempDir.resolve("src");
        Files.createDirectories(srcDir);
        Files.writeString(srcDir.resolve("Models.aloft"), """
                model Task {
                    table: "tasks"
                    connection: "default"
                    primaryKey: "id"
                    timestamps: true
                    id int
                    *title string
                    done bool = false
                }
                """);

        Path dbPath = tempDir.resolve("migrate-test.sqlite");
        Path configFile = tempDir.resolve("project.json");
        Files.writeString(configFile, """
                {
                  "project": {
                    "name": "MigrateTest",
                    "package": "com.example.migrate",
                    "version": "1.0.0"
                  },
                  "databases": [
                    {
                      "connection": {
                        "name": "default",
                        "type": "sqlite",
                        "path": "%s"
                      }
                    }
                  ]
                }
                """.formatted(dbPath.toAbsolutePath().toString().replace("\\", "\\\\")));

        Migrate.MigrationResult result = Migrate.runMigration(configFile.toString(), srcDir.toString());
        assertTrue(result.isSuccess(), () -> "Expected migration success, got errors: " + result.getErrors());
        assertEquals(1, result.getMigratedCount());
        assertTrue(result.getMigratedTables().contains("tasks"));
        assertTrue(Files.exists(dbPath), "SQLite database file should be created by migration");

        // Verify the migrated table is immediately usable via JFlux 1.2.1 + _AloftModel
        AloftCompiler compiler = new AloftCompiler(srcDir.toString(), false);
        ModelAloftObject taskModelObj = compiler.getRegister().getModel("Task");
        assertNotNull(taskModelObj);
        Db verifyDb = new Db(new DbConnectionSqlLiteDetails(dbPath.toAbsolutePath().toString()));
        try {
            _AloftModel taskModel = taskModelObj.buildModel(verifyDb);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("title", "Build iOS Swift compiler");
            row.put("done", false);
            taskModel.create(row);
            assertEquals(1, taskModel.all().size());
            assertEquals("Build iOS Swift compiler", taskModel.where("title", "Build iOS Swift compiler").first().get("title"));
        } finally {
            verifyDb.close();
        }
    }
}
