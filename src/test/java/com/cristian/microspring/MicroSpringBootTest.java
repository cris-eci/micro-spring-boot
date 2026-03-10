package com.cristian.microspring;

import com.cristian.microspring.annotations.GetMapping;
import com.cristian.microspring.annotations.RequestParam;
import com.cristian.microspring.annotations.RestController;
import com.cristian.microspring.server.HttpRequest;
import com.cristian.microspring.server.HttpServer;

import org.junit.jupiter.api.*;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Automated tests for the MicroSpringBoot framework.
 *
 * <ul>
 *   <li>Unit tests – HttpRequest parsing, annotation detection, route resolution.</li>
 *   <li>Integration tests – full HTTP round-trip via a real ServerSocket.</li>
 * </ul>
 */
class MicroSpringBootTest {

    // =========================================================================
    // Helpers / Fixtures
    // =========================================================================

    /** Minimal @RestController used only in tests. */
    @RestController
    public static class TestController {

        @GetMapping("/hello")
        public String hello(@RequestParam(value = "name", defaultValue = "World") String name) {
            return "Hello " + name;
        }

        @GetMapping("/pi")
        public String pi() {
            return String.valueOf(Math.PI);
        }
    }

    /** A plain class without @RestController – should NOT be picked up. */
    public static class NotAController {
        @GetMapping("/ignored")
        public String ignored() { return "ignored"; }
    }

    // =========================================================================
    // Unit tests – HttpRequest
    // =========================================================================

    @Test
    void httpRequest_getValues_returnsCorrectValue() {
        var req = new HttpRequest("GET", "/hello", "name=Pedro");
        assertEquals("Pedro", req.getValues("name"));
    }

    @Test
    void httpRequest_missingParam_returnsEmpty() {
        var req = new HttpRequest("GET", "/hello", "name=Pedro");
        assertEquals("", req.getValues("age"));
    }

    @Test
    void httpRequest_nullQuery_doesNotThrow() {
        var req = new HttpRequest("GET", "/pi", null);
        assertEquals("", req.getValues("anything"));
    }

    @Test
    void httpRequest_multipleParams_parsedCorrectly() {
        var req = new HttpRequest("GET", "/search", "q=java&lang=en&page=2");
        assertEquals("java", req.getValues("q"));
        assertEquals("en",   req.getValues("lang"));
        assertEquals("2",    req.getValues("page"));
    }

    @Test
    void httpRequest_urlEncodedValue_decodedCorrectly() {
        var req = new HttpRequest("GET", "/hello", "name=John%20Doe");
        assertEquals("John Doe", req.getValues("name"));
    }

    // =========================================================================
    // Unit tests – Annotations
    // =========================================================================

    @Test
    void restController_annotationPresent_onTestController() {
        assertTrue(TestController.class.isAnnotationPresent(RestController.class));
    }

    @Test
    void restController_annotationAbsent_onNotAController() {
        assertFalse(NotAController.class.isAnnotationPresent(RestController.class));
    }

    @Test
    void getMapping_valueResolvedCorrectly() throws Exception {
        var method = TestController.class.getMethod("pi");
        assertTrue(method.isAnnotationPresent(GetMapping.class));
        assertEquals("/pi", method.getAnnotation(GetMapping.class).value());
    }

    @Test
    void requestParam_defaultValueUsedWhenParamMissing() throws Exception {
        var method = TestController.class.getMethod("hello", String.class);
        var param  = method.getParameters()[0];
        assertTrue(param.isAnnotationPresent(RequestParam.class));
        assertEquals("World", param.getAnnotation(RequestParam.class).defaultValue());
    }

    // =========================================================================
    // Unit tests – MicroSpringBoot route registration
    // =========================================================================

    @Test
    void registerRoutes_registersEndpointsFromController() throws Exception {
        // registerRoutes should complete without throwing, and routes should
        // remain available for the integration tests that follow.
        MicroSpringBoot fw = new MicroSpringBoot();
        fw.registerRoutes(List.of(TestController.class));
        // No clearRoutes() here – @BeforeAll already registered the same routes
        // and the integration tests still need them.
    }

    @Test
    void scanClasspath_detectsRestControllers() {
        // The test controller is in the test classpath, so scanClasspath should find it
        MicroSpringBoot fw = new MicroSpringBoot();
        List<Class<?>> found = fw.scanClasspath();
        assertTrue(found.stream().anyMatch(c -> c.equals(TestController.class)),
                "Expected TestController to be discovered on the classpath");
    }

    @Test
    void scanClasspath_doesNotIncludeNonControllers() {
        MicroSpringBoot fw = new MicroSpringBoot();
        List<Class<?>> found = fw.scanClasspath();
        assertFalse(found.stream().anyMatch(c -> c.equals(NotAController.class)),
                "NotAController should NOT be discovered");
    }

    // =========================================================================
    // Integration tests – full HTTP round-trip
    // =========================================================================

    private static final int TEST_PORT = 18181;
    private static Thread serverThread;
    private static java.net.http.HttpClient httpClient;

    @BeforeAll
    static void startServer() throws Exception {
        HttpServer.clearRoutes();
        MicroSpringBoot fw = new MicroSpringBoot();
        fw.registerRoutes(List.of(TestController.class));

        serverThread = new Thread(() -> {
            try {
                HttpServer.start(TEST_PORT);
            } catch (IOException ignored) { /* server stopped */ }
        });
        serverThread.setDaemon(true);
        serverThread.start();

        // Allow time for the server to bind
        Thread.sleep(300);

        httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    @AfterAll
    static void stopServer() throws Exception {
        HttpServer.stop();
        serverThread.join(1000);
        HttpServer.clearRoutes();
    }

    private String get(String path) throws Exception {
        var request = java.net.http.HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + TEST_PORT + path))
                .GET()
                .build();
        HttpResponse<String> response = httpClient.send(request,
                HttpResponse.BodyHandlers.ofString());
        return response.body();
    }

    @Test
    void integration_helloEndpoint_withName() throws Exception {
        assertEquals("Hello Cristian", get("/App/hello?name=Cristian"));
    }

    @Test
    void integration_helloEndpoint_defaultName() throws Exception {
        assertEquals("Hello World", get("/App/hello"));
    }

    @Test
    void integration_piEndpoint_returnsPI() throws Exception {
        assertEquals(String.valueOf(Math.PI), get("/App/pi"));
    }

    @Test
    void integration_unknownEndpoint_returns404() throws Exception {
        var request = java.net.http.HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + TEST_PORT + "/App/nonexistent"))
                .GET()
                .build();
        HttpResponse<String> response = httpClient.send(request,
                HttpResponse.BodyHandlers.ofString());
        assertEquals(404, response.statusCode());
    }

    @Test
    void integration_staticFile_indexHtml() throws Exception {
        var request = java.net.http.HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + TEST_PORT + "/index.html"))
                .GET()
                .build();
        HttpResponse<String> response = httpClient.send(request,
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("MicroSpringBoot"));
    }
}
