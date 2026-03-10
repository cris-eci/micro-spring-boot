package com.cristian.microspring.server;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Represents an incoming HTTP request. Provides access to the HTTP method,
 * path, and parsed query parameters.
 */
public class HttpRequest {

    private final String method;
    private final String path;
    private final Map<String, String> queryParams;

    public HttpRequest(String method, String path, String queryString) {
        this.method = method;
        this.path = path;
        this.queryParams = new HashMap<>();
        if (queryString != null && !queryString.isEmpty()) {
            parseQueryString(queryString);
        }
    }

    private void parseQueryString(String queryString) {
        for (String pair : queryString.split("&")) {
            String[] kv = pair.split("=", 2);
            String key = URLDecoder.decode(kv[0], StandardCharsets.UTF_8);
            String value = kv.length == 2
                    ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8)
                    : "";
            queryParams.put(key, value);
        }
    }

    /**
     * Returns the value of a query parameter by name, or empty string if absent.
     */
    public String getValues(String param) {
        return queryParams.getOrDefault(param, "");
    }

    public String getMethod()  { return method; }
    public String getPath()    { return path; }

    public Map<String, String> getQueryParams() {
        return Collections.unmodifiableMap(queryParams);
    }
}
