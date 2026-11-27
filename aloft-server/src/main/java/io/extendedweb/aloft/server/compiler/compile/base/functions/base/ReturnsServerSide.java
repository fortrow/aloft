package io.extendedweb.aloft.server.compiler.compile.base.functions.base;

import io.extendedweb.aloft.server.compiler.compile.base.AloftServerFunction;

import java.util.ArrayList;

public interface ReturnsServerSide {
    ArrayList<AloftFunctionObject> serverObjects();
}
