package io.extendedweb.aloft.server.compiler.codegen;

import io.extendedweb.aloft.server.compiler.ir.AloftAppIR;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * Contract implemented by each compilation target backend (Java Backend/Web, Docker,
 * Desktop Windows/Linux, Android Java, Apple SwiftUI).
 */
public interface AloftTargetEmitter {
    String targetName();
    List<Path> emit(AloftAppIR ir, Path targetOutDir) throws IOException;
}
