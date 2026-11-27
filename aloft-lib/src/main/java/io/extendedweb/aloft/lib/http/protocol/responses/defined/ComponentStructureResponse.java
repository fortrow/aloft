package io.extendedweb.aloft.lib.http.protocol.responses.defined;

import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.lib.client.ClientInfo;
import io.extendedweb.aloft.lib.http.protocol.responses.base.DefinedResponse;
import io.extendedweb.aloft.lib.http.protocol.responses.base.ResponseObject;
import io.extendedweb.aloft.lib.http.supporting.*;
import io.extendedweb.aloft.lib.lang.types.t.StringT;

public class ComponentStructureResponse extends DefinedResponse {

    public ComponentStructureResponse(RequestParams params, AppConfig config) {
        super(params, config);
    }

    @Override
    protected ResponseObject buildResponse() {
        ResponseObject root = new ResponseObject("application");

        return root;
    }
}
