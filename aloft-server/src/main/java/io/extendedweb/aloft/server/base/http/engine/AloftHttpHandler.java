package io.extendedweb.aloft.server.base.http.engine;

@FunctionalInterface
public interface AloftHttpHandler {
    void handle(AloftHttpRequest request, AloftHttpResponse response) throws Exception;
}
