package io.extendedweb.aloft.lib.html.elements.files;

import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.lib.client.ClientInfo;
import io.extendedweb.aloft.lib.client.ClientSession;
import io.extendedweb.aloft.lib.http.supporting.*;

public class ImageEndpoint extends Endpoint {

    private Image img;

    public ImageEndpoint(RequestParams params, AppConfig config, Image img) {
        super(params, config);
        this.img = img;
    }

    public Image getImg() {
        return img;
    }

}