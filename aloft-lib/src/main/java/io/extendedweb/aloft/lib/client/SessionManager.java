package io.extendedweb.aloft.lib.client;

import com.fortrow.jflux.db.connectors.RedisConnection;

import java.util.ArrayList;

public class SessionManager {

    private RedisConnection redis;
    private ArrayList<ClientSession> sessions;
    private CookieManager cookieManager;

}
