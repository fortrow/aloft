package io.extendedweb.aloft.lib.http.protocol.responses.defined;

import com.sun.net.httpserver.HttpExchange;
import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.lib.application.config.MiddlewareList;
import io.extendedweb.aloft.lib.client.ClientInfo;
import io.extendedweb.aloft.lib.client.ClientSession;
import io.extendedweb.aloft.lib.http.protocol.responses.base.DefinedResponse;
import io.extendedweb.aloft.lib.http.protocol.responses.base.ResponseObject;
import io.extendedweb.aloft.lib.http.supporting.*;

public class ComponentStateResponse extends DefinedResponse {

    public ComponentStateResponse(RequestParams params, AppConfig config) {
        super(params, config);
    }

    @Override
    protected ResponseObject buildResponse() {
        return null;
    }

}
