package io.extendedweb.aloft.lib.html.elements.css;

import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.lib.client.ClientInfo;
import io.extendedweb.aloft.lib.client.ClientSession;
import io.extendedweb.aloft.lib.html.elements.js.JavaScript;
import io.extendedweb.aloft.lib.http.supporting.*;

public class FontEndpoint extends Endpoint {

    private Font font;

    public FontEndpoint(RequestParams params, AppConfig config, Font font) {
        super(params, config);
        this.font = font;
    }

    public Font getFont() {
        return font;
    }

}
