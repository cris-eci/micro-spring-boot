# MicroSpringBoot – Apache-like Web Server with IoC Framework

A lightweight HTTP server built from scratch in Java that demonstrates:

- **Java Reflection** for component scanning and method invocation
- **Custom annotations** (`@RestController`, `@GetMapping`, `@RequestParam`) that mirror Spring Boot's API
- **IoC container** – the framework discovers and wires controllers automatically
- **Static file serving** – HTML, CSS, JS, PNG and other assets from the classpath
- **Non-concurrent request handling** – sequential, single-threaded model

---

## Architecture

```
other-web-server/
├── src/main/java/com/cristian/microspring/
│   ├── annotations/
│   │   ├── RestController.java   ← marks a class as a web controller
│   │   ├── GetMapping.java       ← maps a method to a GET route
│   │   └── RequestParam.java     ← binds a method param to a query-string key
│   ├── server/
│   │   ├── HttpServer.java       ← raw ServerSocket HTTP server
│   │   ├── HttpRequest.java      ← parsed HTTP request (method, path, query params)
│   │   ├── HttpResponse.java     ← mutable HTTP response (status, content-type)
│   │   └── WebMethod.java        ← functional interface for route handlers
│   ├── app/
│   │   ├── HelloController.java  ← example controller (plain endpoints)
│   │   └── GreetingController.java ← example controller (@RequestParam)
│   └── MicroSpringBoot.java      ← entry point: classpath scanner + route wiring
└── src/main/resources/webroot/public/
    ├── index.html
    ├── styles.css
    └── app.js
```

### How IoC works

1. `MicroSpringBoot` reads the JVM's `java.class.path` property and recursively loads every `.class` file.
2. Each loaded class is checked for `@RestController`.
3. Annotated classes are **instantiated via reflection** (`getDeclaredConstructor().newInstance()`).
4. Every method annotated with `@GetMapping` is registered as an HTTP route in `HttpServer`.
5. At request time, `@RequestParam`-annotated parameters are resolved from the query string; absent parameters use `defaultValue`.

---

## Requirements

| Tool  | Version |
|-------|---------|
| Java  | 17+     |
| Maven | 3.8+    |

---

## Build

```bash
cd other-web-server
mvn clean package
```

This produces a fat JAR at `target/other-web-server-1.0-SNAPSHOT.jar` that contains all classes and resources.

---

## Run

### From the fat JAR (recommended)
```bash
java -jar target/other-web-server-1.0-SNAPSHOT.jar
```

### From the classes directory (classpath scan mode)
```bash
java -cp target/classes com.cristian.microspring.MicroSpringBoot
```

### Explicit class mode (specify one or more controllers)
```bash
java -cp target/classes com.cristian.microspring.MicroSpringBoot \
     com.cristian.microspring.app.GreetingController
```

The server starts on **http://localhost:8080**.

---

## Available Endpoints

| Endpoint | Description |
|----------|-------------|
| `GET /` | Serves `index.html` (static) |
| `GET /App/` | Root greeting from `HelloController` |
| `GET /App/pi` | Returns `3.141592653589793` |
| `GET /App/greeting` | Returns `Hola World!` (default) |
| `GET /App/greeting?name=Ana` | Returns `Hola Ana!` |
| `GET /App/counter` | Returns incrementing request count |

---

## Example Controllers

```java
@RestController
public class GreetingController {

    private static final String TEMPLATE = "Hola %s!";
    private final AtomicLong counter = new AtomicLong();

    @GetMapping("/greeting")
    public String greeting(@RequestParam(value = "name", defaultValue = "World") String name) {
        return String.format(TEMPLATE, name);
    }
}
```

```java
@RestController
public class HelloController {

    @GetMapping("/")
    public String index() {
        return "Greetings from MicroSpringBoot!";
    }

    @GetMapping("/pi")
    public String pi() {
        return String.valueOf(Math.PI);
    }
}
```

---

## Tests

Run the automated test suite:

```bash
mvn test
```

The test suite covers:

| Category | Test |
|----------|------|
| Unit | `HttpRequest` query param parsing |
| Unit | URL-encoded parameter decoding |
| Unit | `@RestController` / `@GetMapping` / `@RequestParam` annotation detection |
| Unit | `@RequestParam` default value resolution |
| Unit | Classpath scanner finds `@RestController` classes |
| Unit | Classpath scanner excludes non-annotated classes |
| Integration | `GET /App/hello?name=Cristian` → `Hello Cristian` |
| Integration | `GET /App/hello` → `Hello World` (default param) |
| Integration | `GET /App/pi` → π value |
| Integration | Unknown route → HTTP 404 |
| Integration | `GET /index.html` → HTTP 200 with HTML body |

### Test evidence

```
[INFO] -------------------------------------------------------
[INFO]  T E S T S
[INFO] -------------------------------------------------------
[INFO] Running com.cristian.microspring.MicroSpringBootTest
[MicroSpring] Registered GET /App/pi  ->  TestController#pi()
[MicroSpring] Registered GET /App/hello  ->  TestController#hello()
Server listening on http://localhost:18181
[MicroSpring] Discovered @RestController: com.cristian.microspring.MicroSpringBootTest$TestController
[MicroSpring] Discovered @RestController: com.cristian.microspring.app.HelloController
[MicroSpring] Discovered @RestController: com.cristian.microspring.app.GreetingController
[Request] GET /App/hello?name=Cristian HTTP/1.1
[Request] GET /App/hello HTTP/1.1
[Request] GET /index.html HTTP/1.1
[Request] GET /App/nonexistent HTTP/1.1
[Request] GET /App/pi HTTP/1.1
[INFO] Tests run: 17, Failures: 0, Errors: 0, Skipped: 0
[INFO]
[INFO] BUILD SUCCESS
```

---

## Adding Your Own Controller

1. Create a class in `src/main/java/…` annotated with `@RestController`.
2. Add methods annotated with `@GetMapping` that return `String`.
3. Use `@RequestParam` for query parameters (with optional `defaultValue`).
4. Rebuild – MicroSpringBoot discovers it automatically on the next startup.

```java
package com.cristian.microspring.app;

import com.cristian.microspring.annotations.*;

@RestController
public class MyController {

    @GetMapping("/hello")
    public String hello(@RequestParam(value = "name", defaultValue = "stranger") String name) {
        return "Hi, " + name + "!";
    }
}
```

---

## AWS Deployment

1. Build the fat JAR: `mvn clean package`
2. Copy to the EC2 instance: `scp target/other-web-server-1.0-SNAPSHOT.jar ec2-user@<EC2_IP>:~`
3. Open port 8080 in the EC2 security group.
4. Run on the instance: `java -jar other-web-server-1.0-SNAPSHOT.jar`
5. Access at `http://<EC2_IP>:8080`
