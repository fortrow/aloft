package io.extendedweb.aloft.server.base.debug;

import com.fortrow.jflux.todash.__;
import com.fortrow.jflux.websockets.server.FluxWebSocketSession;
import io.extendedweb.aloft.server.base.websocket.WebSockServer;
import org.json.simple.JSONObject;

public class ReloadServer extends WebSockServer {

    public ReloadServer(String host, int port, String path) throws Exception {
        super(host, port, path);
    }

    @Override
    protected boolean validateConnection(FluxWebSocketSession session) {
        return true;
    }

    @Override
    protected void onConnect(String sessionId) {
        __.printPrettyLn("New reload server connection.", __.TextColor.GREEN);
    }

    @Override
    protected void onMessage(String sessionId, JSONObject json) {
        __.printPrettyLn("New request for hot reload.");
    }

    @Override
    protected void onClose(String sessionId) {
        __.printPrettyLn("Closing reload server connection.", __.TextColor.YELLOW);
    }
}
