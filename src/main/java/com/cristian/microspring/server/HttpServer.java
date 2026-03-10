package com.cristian.microspring.server;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Lightweight, single-threaded HTTP server.
 *
 * <h3>REST endpoints</h3>
 * Register a handler with {@link #get(String, WebMethod)}. The endpoint is
 * reachable at {@code /App<path>}, e.g.  {@code /App/greeting?name=World}.
 *
 * <h3>Static files</h3>
 * Configure the classpath root with {@link #staticfiles(String)}.
 * Files are served directly from that location, e.g. {@code /index.html}.
 */
public class HttpServer {

    public static final int PORT = 8080;

    private static final String REST_PREFIX = "/App";

    private static final Map<String, WebMethod> endpoints = new HashMap<>();
    private static String staticFilesLocation = "/webroot/public";
    private static ServerSocket activeServerSocket;

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /** Registers a GET handler for the given route (e.g. {@code "/hello"}). */
    public static void get(String path, WebMethod handler) {
        endpoints.put(path, handler);
    }

    /** Sets the classpath-relative directory used for static file serving. */
    public static void staticfiles(String location) {
        staticFilesLocation = location;
    }

    /** Starts the server on {@value PORT} and blocks indefinitely. */
    public static void start() throws IOException {
        start(PORT);
    }

    /** Starts the server on the given port and blocks indefinitely. */
    public static void start(int port) throws IOException {
        activeServerSocket = new ServerSocket(port);
        System.out.println("Server listening on http://localhost:" + port);
        try (ServerSocket ss = activeServerSocket) {
            while (!ss.isClosed()) {
                try (Socket client = ss.accept()) {
                    handleConnection(client);
                } catch (IOException e) {
                    if (!ss.isClosed()) {
                        System.err.println("Connection error: " + e.getMessage());
                    }
                }
            }
        }
    }

    /** Stops the server gracefully. */
    public static void stop() throws IOException {
        if (activeServerSocket != null && !activeServerSocket.isClosed()) {
            activeServerSocket.close();
        }
    }

    /** Removes all registered routes (useful for resetting state in tests). */
    public static void clearRoutes() {
        endpoints.clear();
    }

    // -------------------------------------------------------------------------
    // Request / Response handling
    // -------------------------------------------------------------------------

    private static void handleConnection(Socket client) throws IOException {
        OutputStream out = client.getOutputStream();
        BufferedReader in = new BufferedReader(
                new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));

        String requestLine = in.readLine();
        if (requestLine == null || requestLine.isBlank()) return;

        System.out.println("[Request] " + requestLine);

        String[] tokens = requestLine.split(" ");
        if (tokens.length < 2) return;

        String httpMethod = tokens[0];
        String rawUri     = tokens[1];

        // Consume headers
        String header;
        while ((header = in.readLine()) != null && !header.isBlank()) { /* ignore */ }

        URI uri;
        try {
            uri = new URI(rawUri);
        } catch (URISyntaxException e) {
            sendError(out, 400, "Bad Request");
            return;
        }

        String path  = uri.getPath();
        String query = uri.getRawQuery();

        if (path.startsWith(REST_PREFIX + "/") || path.equals(REST_PREFIX)) {
            handleRestRequest(out, httpMethod, path, query);
        } else {
            serveStaticFile(out, path);
        }
    }

    private static void handleRestRequest(OutputStream out, String httpMethod,
                                          String path, String query) throws IOException {
        String routeKey = path.substring(REST_PREFIX.length());
        if (routeKey.isEmpty()) routeKey = "/";

        WebMethod handler = endpoints.get(routeKey);
        if (handler == null) {
            sendError(out, 404, "No endpoint registered for: " + routeKey);
            return;
        }

        HttpRequest  req = new HttpRequest(httpMethod, routeKey, query);
        HttpResponse res = new HttpResponse();

        String body;
        try {
            body = handler.handle(req, res);
        } catch (Exception e) {
            sendError(out, 500, "Handler error: " + e.getMessage());
            return;
        }

        sendText(out, res.getStatusCode(), res.getContentType(), body);
    }

    // -------------------------------------------------------------------------
    // Static file serving
    // -------------------------------------------------------------------------

    private static void serveStaticFile(OutputStream out, String path) throws IOException {
        if (path.equals("/") || path.isBlank()) {
            path = "/index.html";
        }

        String resourcePath = staticFilesLocation + path;
        InputStream fileStream = HttpServer.class.getResourceAsStream(resourcePath);

        if (fileStream == null) {
            sendError(out, 404, "File not found: " + path);
            return;
        }

        byte[] bytes = fileStream.readAllBytes();
        fileStream.close();

        String contentType = detectContentType(path);
        String responseHeader = "HTTP/1.1 200 OK\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Length: " + bytes.length + "\r\n"
                + "\r\n";

        out.write(responseHeader.getBytes(StandardCharsets.UTF_8));
        out.write(bytes);
        out.flush();
    }

    // -------------------------------------------------------------------------
    // Response helpers
    // -------------------------------------------------------------------------

    private static void sendText(OutputStream out, int status,
                                 String contentType, String body) throws IOException {
        byte[] bodyBytes = body.getBytes(StandardCharsets.UTF_8);
        String h = "HTTP/1.1 " + status + " " + reasonPhrase(status) + "\r\n"
                + "Content-Type: " + contentType + "; charset=UTF-8\r\n"
                + "Content-Length: " + bodyBytes.length + "\r\n"
                + "\r\n";
        out.write(h.getBytes(StandardCharsets.UTF_8));
        out.write(bodyBytes);
        out.flush();
    }

    static void sendError(OutputStream out, int status, String message) throws IOException {
        sendText(out, status, "text/plain", status + " " + reasonPhrase(status) + ": " + message);
    }

    // -------------------------------------------------------------------------
    // Utilities
    // -------------------------------------------------------------------------

    private static String detectContentType(String path) {
        if (path.endsWith(".html") || path.endsWith(".htm")) return "text/html";
        if (path.endsWith(".css"))                           return "text/css";
        if (path.endsWith(".js"))                            return "application/javascript";
        if (path.endsWith(".json"))                          return "application/json";
        if (path.endsWith(".png"))                           return "image/png";
        if (path.endsWith(".jpg") || path.endsWith(".jpeg")) return "image/jpeg";
        if (path.endsWith(".gif"))                           return "image/gif";
        if (path.endsWith(".ico"))                           return "image/x-icon";
        if (path.endsWith(".svg"))                           return "image/svg+xml";
        return "application/octet-stream";
    }

    private static String reasonPhrase(int code) {
        return switch (code) {
            case 200 -> "OK";
            case 400 -> "Bad Request";
            case 404 -> "Not Found";
            case 500 -> "Internal Server Error";
            default  -> "Unknown";
        };
    }
}
