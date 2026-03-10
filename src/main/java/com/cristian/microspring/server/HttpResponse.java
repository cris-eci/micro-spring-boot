package com.cristian.microspring.server;

/**
 * Represents the HTTP response that will be sent back to the client.
 * Allows the handler to customise the status code and content type.
 */
public class HttpResponse {

    private int statusCode = 200;
    private String contentType = "text/plain";

    public int    getStatusCode()  { return statusCode; }
    public String getContentType() { return contentType; }

    public void setStatusCode(int statusCode)       { this.statusCode = statusCode; }
    public void setContentType(String contentType)  { this.contentType = contentType; }
}
