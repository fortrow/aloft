package io.extendedweb.aloft.server.compiler.compile.base;

import com.fortrow.jflux.todash.__;
import org.antlr.v4.runtime.*;
import io.extendedweb.aloft.lib._AloftProject;
import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.lib.modules.AloftModuleLoader;
import io.extendedweb.aloft.lib.modules.AloftModuleRegistry;
import io.extendedweb.aloft.lib.modules.AloftSourceBundle;
import io.extendedweb.aloft.server.base.debug.FileWatcher;
import io.extendedweb.aloft.server.compiler.compile.base.objects.CallableAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ClassAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ComponentAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ElementAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ModelAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.objects.PageAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ProjectAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.objects.QueryAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.objects.RouteGroupAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ThemeAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.compiler.compile.base.register.ComponentObjectRegister;
import io.extendedweb.aloft.server.compiler.compile.supporting.ContextContainer;
import io.extendedweb.aloft.server.compiler.exceptions.CompilerException;
import io.extendedweb.aloft.server.grammar.antlr.AloftLexer;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class AloftCompiler {

    private File dir = null;
    private boolean debug = false;
    private FileWatcher watcher = null;
    private CompiledObjectsRegister compiledObjects = null;
    private AppConfig config;
    private _AloftProject project;
    private final Set<String> visitedFiles = new HashSet<>();
    private final List<String> errors = new ArrayList<>();
    private volatile Runnable onReload;
    private AloftModuleLoader moduleLoader;
    private AloftModuleRegistry moduleRegistry = new AloftModuleRegistry();

    public void setOnReload(Runnable onReload) {
        this.onReload = onReload;
    }

    public AloftModuleRegistry getModuleRegistry() {
        return moduleRegistry;
    }

    private void loadModulesAndCompileBundles() {
        try {
            if (this.moduleLoader != null) {
                this.moduleLoader.close();
            }
            this.moduleLoader = new AloftModuleLoader();
            java.nio.file.Path rootPath = this.dir != null ? this.dir.toPath() : null;
            this.moduleRegistry = this.moduleLoader.loadAll(this.config, rootPath);
            for (AloftSourceBundle bundle : this.moduleRegistry.getAllAloftSources()) {
                compileSourceBundle(bundle);
            }
        } catch (Exception e) {
            errors.add("Module loader error: " + e.getMessage());
        }
    }

    public synchronized void recompileAll() {
        this.visitedFiles.clear();
        this.errors.clear();
        this.compiledObjects = new CompiledObjectsRegister(new ComponentObjectRegister());
        loadModulesAndCompileBundles();
        if (this.config != null && this.config.getEntryPoint() != null) {
            compileFile(this.config.getEntryPoint());
            this.project = compiledObjects.buildProject(this.config);
            if (this.project == null) {
                this.config.buildCache(compiledObjects.getRouteCache());
            }
        } else if (this.dir != null) {
            compileAll();
            this.project = compiledObjects.buildProject(this.config);
        }
    }

    // Debugging / directory-scan constructor
    public AloftCompiler(String dir, boolean debug) {
        this.dir = new File(dir);
        this.debug = debug;
        ComponentObjectRegister components = new ComponentObjectRegister();
        this.compiledObjects = new CompiledObjectsRegister(components);
        loadModulesAndCompileBundles();
        compileAll();
        this.project = compiledObjects.buildProject(null);
        startWatcherIfDebug();
    }

    public AloftCompiler(AppConfig config, boolean debug) {
        this.dir = new File(config.getProjectRootPath());
        this.config = config;
        this.debug = debug;
        this.compiledObjects = new CompiledObjectsRegister(new ComponentObjectRegister());
        loadModulesAndCompileBundles();
        compileFile(config.getEntryPoint());
        this.project = compiledObjects.buildProject(this.config);
        if (this.project == null) {
            this.config.buildCache(compiledObjects.getRouteCache());
        }
        startWatcherIfDebug();
    }

    public AloftCompiler(File entryPoint, boolean debug) {
        this.dir = entryPoint.getParentFile();
        this.debug = debug;
        this.compiledObjects = new CompiledObjectsRegister(new ComponentObjectRegister());
        loadModulesAndCompileBundles();
        compileFile(entryPoint);
        this.project = compiledObjects.buildProject(null);
        startWatcherIfDebug();
    }

    public AppConfig getConfig() {
        return config;
    }

    public _AloftProject getProject() {
        return project;
    }

    public ProjectAloftObject getProjectObject() {
        return compiledObjects.getProject();
    }

    public CompiledObjectsRegister getRegister() {
        return compiledObjects;
    }

    public List<String> getErrors() {
        return Collections.unmodifiableList(errors);
    }

    public boolean hasErrors() {
        return !errors.isEmpty();
    }

    private void startWatcherIfDebug() {
        if (this.debug && this.dir != null) {
            watcher = new FileWatcher(this.dir) {
                @Override
                protected void compile(FileContains file) {
                    recompileAll();
                    Runnable cb = onReload;
                    if (cb != null) {
                        try { cb.run(); } catch (Exception ignored) { }
                    }
                }
            };
        }
    }

    private void compileAll() {
        File[] files = this.dir.listFiles();
        if (files != null) iterate(files);
    }

    private void compileSourceBundle(AloftSourceBundle bundle) {
        if (bundle == null || bundle.getSource().isBlank()) return;
        String virtualKey = "module://" + bundle.getVirtualFileName();
        if (!visitedFiles.add(virtualKey)) return;
        File virtualFile = new File(bundle.getVirtualFileName());
        try {
            List<String> syntaxErrors = new ArrayList<>();
            BaseErrorListener errListener = new BaseErrorListener() {
                @Override
                public void syntaxError(Recognizer<?, ?> r, Object sym, int line, int col, String msg, RecognitionException e) {
                    syntaxErrors.add(bundle.getVirtualFileName() + " [" + line + ":" + col + "]: " + msg);
                }
            };
            Lexer lexer = new AloftLexer(CharStreams.fromString(bundle.getSource(), bundle.getVirtualFileName()));
            lexer.removeErrorListeners();
            lexer.addErrorListener(errListener);
            TokenStream tokenStream = new CommonTokenStream(lexer);
            AloftParser parser = new AloftParser(tokenStream);
            parser.removeErrorListeners();
            parser.addErrorListener(errListener);

            AloftParser.RContext r = parser.r();
            if (!syntaxErrors.isEmpty()) {
                errors.addAll(syntaxErrors);
                return;
            }
            compileSyntaxNodes(r.syntax(), virtualFile, false);
        } catch (CompilerException e) {
            errors.add(e.getMessage());
        } catch (Exception e) {
            errors.add(bundle.getVirtualFileName() + ": " + e.getMessage());
        }
    }

    private void compileSyntaxNodes(List<AloftParser.SyntaxContext> root, File file, boolean allowImports) throws CompilerException {
        for (int i = 0; i < root.size(); i++) {
            if (__.isset(root.get(i).declare_variable()) && i + 1 < root.size() && __.isset(root.get(i + 1).class_decl())) {
                String stray = root.get(i).declare_variable().getText().trim();
                if ("server".equals(stray) || "client".equals(stray) || "universal".equals(stray)) {
                    new ContextContainer(root.get(i), file).e(
                            "Class modifier '" + stray + "' is not supported. All Aloft classes are universal; declare 'class "
                                    + root.get(i + 1).class_decl().var_name(0).getText() + "' directly.",
                            CompilerException.ExceptionType.CRITICAL);
                } else if ("callable".equals(stray)) {
                    new ContextContainer(root.get(i), file).e(
                            "Use '::callable " + root.get(i + 1).class_decl().var_name(0).getText()
                                    + " { ... }' instead of 'callable class'.",
                            CompilerException.ExceptionType.CRITICAL);
                }
            }
            if (allowImports && compileImport(root, i, file)) continue;

            if (isset(ThemeAloftObject.createIf(root, compiledObjects, i, file))) continue;
            if (isset(ElementAloftObject.createIf(root, compiledObjects, i, file))) continue;
            if (isset(ComponentAloftObject.createIf(root, compiledObjects, i, file))) continue;
            if (isset(PageAloftObject.createIf(root, compiledObjects, i, file))) continue;
            if (isset(ModelAloftObject.createIf(root, compiledObjects, i, file))) continue;
            if (isset(QueryAloftObject.createIf(root, compiledObjects, i, file))) continue;
            if (isset(CallableAloftObject.createIf(root, compiledObjects, i, file))) continue;
            if (isset(ClassAloftObject.createIf(root, compiledObjects, i, file))) continue;
            if (isset(RouteGroupAloftObject.createIf(root, compiledObjects, i, file))) continue;
            ProjectAloftObject.createIf(root, compiledObjects, i, file);
        }
    }

    private void compileFile(File file) {
        if (file == null) return;
        String canonical;
        try {
            canonical = file.getCanonicalPath();
        } catch (IOException e) {
            canonical = file.getAbsolutePath();
        }
        if (!visitedFiles.add(canonical)) {
            return; // Already compiled or currently resolving a circular import
        }
        if (!file.exists() || !file.isFile()) {
            errors.add("Source file not found: " + file.getAbsolutePath());
            return;
        }
        try (InputStream stream = new FileInputStream(file)) {
            List<String> syntaxErrors = new ArrayList<>();
            BaseErrorListener errListener = new BaseErrorListener() {
                @Override
                public void syntaxError(Recognizer<?, ?> r, Object sym, int line, int col, String msg, RecognitionException e) {
                    syntaxErrors.add(file.getName() + " [" + line + ":" + col + "]: " + msg);
                }
            };
            Lexer lexer = new AloftLexer(CharStreams.fromStream(stream));
            lexer.removeErrorListeners();
            lexer.addErrorListener(errListener);
            TokenStream tokenStream = new CommonTokenStream(lexer);
            AloftParser parser = new AloftParser(tokenStream);
            parser.removeErrorListeners();
            parser.addErrorListener(errListener);

            AloftParser.RContext r = parser.r();
            if (!syntaxErrors.isEmpty()) {
                errors.addAll(syntaxErrors);
                return;
            }

            compileSyntaxNodes(r.syntax(), file, true);
        } catch (CompilerException e) {
            errors.add(e.getMessage());
        } catch (Exception e) {
            errors.add(file.getName() + ": " + e.getMessage());
        }
    }

    private boolean compileImport(List<AloftParser.SyntaxContext> root, int index, File file) {
        AloftParser.SourceContext ctx = root.get(index).source();
        if (!__.isset(ctx)) return false;
        String raw = __.isset(ctx.string()) ? ctx.string().getText() : ctx.path().getText();
        String path = getFullPathString(raw, file);
        compileFile(new File(path));
        return true;
    }

    private String getFullPathString(String path, File file) {
        if (path == null) return "";
        path = path.trim();
        if ((path.startsWith("\"") && path.endsWith("\"")) || (path.startsWith("'") && path.endsWith("'"))) {
            path = path.substring(1, path.length() - 1);
        }
        if (path.startsWith("/")) return path;
        if (path.startsWith("./")) return new File(file.getParentFile(), path.substring(2)).getPath();
        if (path.startsWith("../")) return new File(file.getParentFile(), path).getPath();
        String rootDir = (config != null && config.getProjectRootPath() != null)
                ? config.getProjectRootPath()
                : (dir != null ? dir.getAbsolutePath() : file.getParent());
        if (path.startsWith("^/")) {
            return new File(rootDir, path.substring(2)).getPath();
        }
        return new File(rootDir, path).getPath();
    }

    private boolean isset(Object o) {
        return o != null;
    }

    private void iterate(File[] files) {
        for (File file : files) {
            if (file.isDirectory()) {
                File[] children = file.listFiles();
                if (children != null) iterate(children);
            } else {
                if (file.getName().endsWith(".aloft")) compileFile(file);
            }
        }
    }

}
