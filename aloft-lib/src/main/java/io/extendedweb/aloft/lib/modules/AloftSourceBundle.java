package io.extendedweb.aloft.lib.modules;

import java.util.Objects;

/**
 * Represents a single {@code .aloft} source file bundled inside a module or community package
 * (for example a community {@code component}, {@code element}, {@code class}, {@code model}, or {@code theme}).
 */
public final class AloftSourceBundle {

    private final String moduleId;
    private final String logicalPath;
    private final String source;

    public AloftSourceBundle(String moduleId, String logicalPath, String source) {
        this.moduleId = Objects.requireNonNull(moduleId, "moduleId");
        this.logicalPath = Objects.requireNonNull(logicalPath, "logicalPath");
        this.source = source != null ? source : "";
    }

    public String getModuleId() { return moduleId; }
    public String getLogicalPath() { return logicalPath; }
    public String getSource() { return source; }

    public String getVirtualFileName() {
        return moduleId + "/" + logicalPath;
    }
}
