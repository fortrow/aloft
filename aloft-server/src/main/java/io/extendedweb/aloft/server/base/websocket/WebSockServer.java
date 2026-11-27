package io.extendedweb.aloft.server.base.websocket;

import com.fortrow.jflux.output.json.JSON;
import com.fortrow.jflux.todash.__;
import com.fortrow.jflux.websockets.server.FluxWebSocketHandler;
import com.fortrow.jflux.websockets.server.FluxWebSocketServer;
import com.fortrow.jflux.websockets.server.FluxWebSocketSession;
import org.java_websocket.handshake.ClientHandshake;
import org.json.simple.JSONObject;

import java.net.InetSocketAddress;
import java.net.URI;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WebSocket server base backed by JFlux's {@link FluxWebSocketServer}.
 */
public abstract class WebSockServer {

    private final String basePath;
    private final String host;
    private volatile int port;
    private FluxWebSocketServer server;
    private final ConcurrentHashMap<String, FluxWebSocketSession> sessionsById = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<FluxWebSocketSession, String> idsBySession = new ConcurrentHashMap<>();

    protected abstract boolean validateConnection(FluxWebSocketSession session);
    protected abstract void onConnect(String sessionId);
    protected abstract void onMessage(String sessionId, JSONObject json);
    protected abstract void onClose(String sessionId);

    public WebSockServer(String host, int port, String path) throws Exception {
        this.host = (host == null || host.isBlank()) ? "127.0.0.1" : host;
        this.port = port;
        this.basePath = path == null ? "/" : (path.startsWith("/") ? path : "/" + path);
        create(new InetSocketAddress(this.host, this.port));
    }

    private void create(InetSocketAddress address) {
        server = new FluxWebSocketServer(address, new FluxWebSocketHandler() {
            @Override
            public void onOpen(FluxWebSocketSession session, ClientHandshake handshake) {
                if (!validateConnection(session)) {
                    session.close(1008, "Connection rejected.");
                    return;
                }
                String id = __.id();
                sessionsById.put(id, session);
                idsBySession.put(session, id);
                JSONObject obj = new JSONObject();
                obj.put("status", "connected");
                obj.put("server_time", System.currentTimeMillis());
                obj.put("id", id);
                sendJson(id, obj);
                WebSockServer.this.onConnect(id);
            }

            @Override
            public void onText(FluxWebSocketSession session, String message) {
                String id = idsBySession.get(session);
                if (id == null) return;
                JSONObject json = JSON.getObject(message);
                json.remove("session_id");
                WebSockServer.this.onMessage(id, json);
            }

            @Override
            public void onClose(FluxWebSocketSession session, int code, String reason, boolean remote) {
                String id = idsBySession.remove(session);
                if (id != null) {
                    sessionsById.remove(id);
                    WebSockServer.this.onClose(id);
                }
            }
        });
    }

    public boolean sendJson(String sessionId, JSONObject jsonObject) {
        FluxWebSocketSession session = sessionsById.get(sessionId);
        if (session == null || !session.isOpen()) return false;
        try {
            session.sendText(JSON.getString(jsonObject, false));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public FluxWebSocketSession getSession(String id) {
        return sessionsById.get(id);
    }

    public void setPort(int port) {
        this.port = port;
        create(new InetSocketAddress(this.host, this.port));
    }

    public void start() {
        server.start();
    }

    public URI getURI() {
        return URI.create("ws://" + host + ":" + port + basePath);
    }

    public void stop() {
        if (server != null) server.close();
    }
}
