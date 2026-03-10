# MicroSpringBoot

> **Apache-like Web Server with IoC Framework using Java Reflection and Annotations**

[![Java](https://img.shields.io/badge/Java-17-blue?logo=openjdk)](https://openjdk.org/projects/jdk/17/)
[![Maven](https://img.shields.io/badge/Maven-3.8%2B-red?logo=apachemaven)](https://maven.apache.org/)
[![JUnit 5](https://img.shields.io/badge/Tests-JUnit%205-green?logo=junit5)](https://junit.org/junit5/)
[![License](https://img.shields.io/badge/License-MIT-lightgrey)](LICENSE)

A production-like, lightweight HTTP server built **entirely from scratch** in Java — no Spring, no external web frameworks. It implements an Inversion of Control (IoC) container that mirrors the Spring Boot programming model through custom Java annotations and runtime reflection.

---

## Table of Contents

1. [Overview](#overview)
2. [Architecture](#architecture)
3. [Project Structure](#project-structure)
4. [Design Decisions](#design-decisions)
5. [Prerequisites](#prerequisites)
6. [Getting Started](#getting-started)
7. [Available Endpoints](#available-endpoints)
8. [Example Controllers](#example-controllers)
9. [Extending the Framework](#extending-the-framework)
10. [Automated Tests](#automated-tests)
11. [AWS Deployment](#aws-deployment)
12. [Running Evidence](#running-evidence)

---

## Overview

MicroSpringBoot demonstrates the following capabilities:

| Capability | Detail |
|---|---|
| **Custom annotations** | `@RestController`, `@GetMapping`, `@RequestParam` — identical API to Spring Boot |
| **Classpath scanning** | Scans the JVM class path at startup to discover all `@RestController` beans |
| **Reflection-based IoC** | Instantiates controllers and invokes handler methods via `java.lang.reflect` |
| **Static file serving** | Serves HTML, CSS, JS, PNG and other assets from the classpath (`/webroot/public`) |
| **HTTP server from scratch** | `ServerSocket` → raw TCP → HTTP/1.1 request/response parsing |
| **Non-concurrent model** | Sequential single-threaded request handling |

---

## Architecture

### High-Level Component Diagram

```mermaid
graph TD
    subgraph Bootstrap ["MicroSpringBoot — Entry Point / IoC Container"]
        A["1. Scan java.class.path\nfor @RestController classes"]
        B["2. Instantiate controllers\nvia reflection"]
        C["3. Register @GetMapping methods\nas routes in HttpServer"]
        D["4. Start HttpServer"]
        A --> B --> C --> D
    end

    subgraph Server ["HttpServer — ServerSocket :8080"]
        E["accept()"]
        F["handleConnection()\nParse HTTP/1.1 request"]
        G{"/App/* ?"}
        E --> F --> G
    end

    subgraph REST ["REST Route Dispatcher"]
        H["Lookup route in endpoints map"]
        I["Build HttpRequest / HttpResponse"]
        J["WebMethod.handle(req, res)\nreflected method invocation"]
        H --> I --> J
    end

    subgraph Static ["Static File Server"]
        K["/webroot/public/"]
        L["index.html | styles.css | app.js"]
        K --> L
    end

    D -->|registers routes| Server
    G -->|yes /App/*| REST
    G -->|no  /*| Static
```

### Request Lifecycle

```mermaid
sequenceDiagram
    participant C as Browser / Client
    participant S as HttpServer
    participant R as Route Dispatcher
    participant H as WebMethod Handler
    participant F as Static File Server

    C->>S: GET /App/greeting?name=Ana HTTP/1.1
    S->>S: Parse request line\n(method, path, query)
    S->>S: Consume HTTP headers

    alt path starts with /App/
        S->>R: routeKey = /greeting
        R->>R: Lookup in endpoints map
        R->>H: handle(HttpRequest, HttpResponse)
        note over H: resolveArgs()\ninjects @RequestParam values
        H-->>R: "Hola Ana!"
        R-->>S: 200 OK  text/plain
    else static file
        S->>F: serveStaticFile(path)
        F-->>S: 200 OK  bytes + content-type
    end

    S-->>C: HTTP/1.1 Response
```

### IoC / Reflection Pipeline

```mermaid
flowchart TD
    A([startup]) --> B

    subgraph Scan ["scanClasspath()"]
        B["Read java.class.path entries\n(directories + fat JAR)"]
        C["For each .class file:\nClass.forName(className)"]
        D{"isAnnotationPresent\n(@RestController)?"}
        E["Add to controllers list"]
        B --> C --> D
        D -- yes --> E
        D -- no  --> C
    end

    E --> F

    subgraph Register ["registerRoutes(controllers)"]
        F["For each controller class"]
        G["getDeclaredConstructor().newInstance()"]
        H["For each method with @GetMapping"]
        I["Read path from\ngetAnnotation(GetMapping.class).value()"]
        J["HttpServer.get(path, lambda)\nmethod.invoke(instance, resolveArgs())"]
        F --> G --> H --> I --> J
    end

    J --> K(["HttpServer.start()\nServer is live on :8080"])
```

---

## Project Structure

```
other-web-server/
├── pom.xml
├── .gitignore
├── README.md
└── src/
    ├── main/
    │   ├── java/com/cristian/microspring/
    │   │   ├── annotations/
    │   │   │   ├── RestController.java      ← @interface: marks IoC component
    │   │   │   ├── GetMapping.java          ← @interface: HTTP GET route
    │   │   │   └── RequestParam.java        ← @interface: query-string binding
    │   │   ├── server/
    │   │   │   ├── HttpServer.java          ← ServerSocket HTTP server
    │   │   │   ├── HttpRequest.java         ← immutable parsed request model
    │   │   │   ├── HttpResponse.java        ← mutable response model
    │   │   │   └── WebMethod.java           ← @FunctionalInterface for handlers
    │   │   ├── app/
    │   │   │   ├── HelloController.java     ← example: plain endpoints
    │   │   │   └── GreetingController.java  ← example: @RequestParam + counter
    │   │   └── MicroSpringBoot.java         ← bootstrap + classpath scanner
    │   └── resources/
    │       └── webroot/public/
    │           ├── index.html
    │           ├── styles.css
    │           └── app.js
    └── test/
        └── java/com/cristian/microspring/
            └── MicroSpringBootTest.java     ← 17 unit + integration tests
```

---

## Design Decisions

### Why `java.lang.reflect` instead of a DI container?
The goal is to demonstrate the *mechanics* of IoC from first principles. The framework uses:
- `Class.forName(name)` to load classes dynamically
- `isAnnotationPresent()` to detect framework annotations at runtime
- `getDeclaredConstructor().newInstance()` to instantiate POJOs
- `Method.invoke(instance, args)` to dispatch HTTP handlers

### Why a fat JAR?
Bundling all classes and resources into a single JAR ensures that classpath scanning can enumerate all classes regardless of deployment environment — local or AWS EC2.

### REST prefix `/App`
All REST endpoints are served under `/App/*` to avoid collisions with static file paths. Static assets live at the root (`/index.html`, `/styles.css`).

### Annotation retention
All three annotations use `@Retention(RetentionPolicy.RUNTIME)` so they are accessible via reflection at runtime — they would be invisible at `CLASS` or `SOURCE` retention.

---

## Prerequisites

| Tool  | Minimum Version | Notes |
|-------|----------------|-------|
| Java  | 17             | Uses `switch` expressions, `var`, text blocks |
| Maven | 3.8            | Surefire 3.x required for JUnit 5 |

---

## Getting Started

### 1. Clone and build

```bash
git clone <YOUR_GITHUB_REPO_URL>
cd other-web-server
mvn clean package
```

This produces:

```
target/other-web-server-1.0-SNAPSHOT.jar   ← fat JAR (classes + resources)
```

### 2. Run locally

```bash
java -jar target/other-web-server-1.0-SNAPSHOT.jar
```

Expected output:

```
[MicroSpring] Discovered @RestController: com.cristian.microspring.app.HelloController
[MicroSpring] Discovered @RestController: com.cristian.microspring.app.GreetingController
[MicroSpring] Registered GET /App/  ->  HelloController#index()
[MicroSpring] Registered GET /App/pi  ->  HelloController#pi()
[MicroSpring] Registered GET /App/greeting  ->  GreetingController#greeting()
[MicroSpring] Registered GET /App/counter  ->  GreetingController#counter()
Server listening on http://localhost:8080
```

Open **http://localhost:8080** in your browser.

### 3. Alternative run modes

```bash
# From compiled classes (auto-scan)
java -cp target/classes com.cristian.microspring.MicroSpringBoot

# Explicit controller(s) via command line
java -cp target/classes com.cristian.microspring.MicroSpringBoot \
     com.cristian.microspring.app.GreetingController
```

---

## Available Endpoints

| Method | Endpoint | Response | Description |
|--------|----------|----------|-------------|
| `GET` | `/` | `text/html` | Serves `index.html` (static) |
| `GET` | `/styles.css` | `text/css` | Stylesheet |
| `GET` | `/app.js` | `application/javascript` | Front-end script |
| `GET` | `/App/` | `text/plain` | Root greeting |
| `GET` | `/App/pi` | `text/plain` | Returns `3.141592653589793` |
| `GET` | `/App/greeting` | `text/plain` | `Hola World!` (default param) |
| `GET` | `/App/greeting?name=Ana` | `text/plain` | `Hola Ana!` |
| `GET` | `/App/counter` | `text/plain` | Incrementing request count |

---

## Example Controllers

### `HelloController` — plain endpoints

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

### `GreetingController` — `@RequestParam` with default value

```java
@RestController
public class GreetingController {

    private static final String TEMPLATE = "Hola %s!";
    private final AtomicLong counter = new AtomicLong();

    @GetMapping("/greeting")
    public String greeting(@RequestParam(value = "name", defaultValue = "World") String name) {
        return String.format(TEMPLATE, name);
    }

    @GetMapping("/counter")
    public String counter() {
        return "Request #" + counter.incrementAndGet();
    }
}
```

---

## Extending the Framework

Adding a new service requires only two steps — **no configuration files, no XML, no wiring code**:

1. Create a class annotated with `@RestController`.
2. Add `String`-returning methods annotated with `@GetMapping`.

```java
package com.cristian.microspring.app;

import com.cristian.microspring.annotations.*;

@RestController
public class MathController {

    @GetMapping("/square")
    public String square(@RequestParam(value = "n", defaultValue = "0") String n) {
        double val = Double.parseDouble(n);
        return String.valueOf(val * val);
    }

    @GetMapping("/sqrt")
    public String sqrt(@RequestParam(value = "n", defaultValue = "1") String n) {
        return String.valueOf(Math.sqrt(Double.parseDouble(n)));
    }
}
```

Rebuild with `mvn package` and the new routes `/App/square` and `/App/sqrt` are live automatically.

---

## Automated Tests

```bash
mvn test
```

### Test coverage

| # | Category | Test description |
|---|----------|-----------------|
| 1 | Unit | `HttpRequest` — correct value returned for present param |
| 2 | Unit | `HttpRequest` — empty string returned for absent param |
| 3 | Unit | `HttpRequest` — no exception when query string is null |
| 4 | Unit | `HttpRequest` — multiple params parsed correctly |
| 5 | Unit | `HttpRequest` — URL-encoded value decoded (`%20` → space) |
| 6 | Unit | `@RestController` annotation present on controller class |
| 7 | Unit | `@RestController` annotation absent on plain class |
| 8 | Unit | `@GetMapping` value resolved correctly via reflection |
| 9 | Unit | `@RequestParam` default value resolved when param is absent |
| 10 | Unit | `registerRoutes()` completes without error |
| 11 | Unit | Classpath scanner discovers `@RestController` classes |
| 12 | Unit | Classpath scanner excludes non-annotated classes |
| 13 | Integration | `GET /App/hello?name=Cristian` → `Hello Cristian` |
| 14 | Integration | `GET /App/hello` → `Hello World` (default value) |
| 15 | Integration | `GET /App/pi` → π string value |
| 16 | Integration | `GET /App/nonexistent` → HTTP 404 |
| 17 | Integration | `GET /index.html` → HTTP 200 + HTML body |

### Console output

```
[INFO] -------------------------------------------------------
[INFO]  T E S T S
[INFO] -------------------------------------------------------
[INFO] Running com.cristian.microspring.MicroSpringBootTest
[MicroSpring] Registered GET /App/pi  ->  TestController#pi()
[MicroSpring] Registered GET /App/hello  ->  TestController#hello()
Server listening on http://localhost:18181
[MicroSpring] Discovered @RestController: ...MicroSpringBootTest$TestController
[MicroSpring] Discovered @RestController: ...app.HelloController
[MicroSpring] Discovered @RestController: ...app.GreetingController
[Request] GET /App/hello?name=Cristian HTTP/1.1
[Request] GET /App/hello HTTP/1.1
[Request] GET /index.html HTTP/1.1
[Request] GET /App/nonexistent HTTP/1.1
[Request] GET /App/pi HTTP/1.1
[INFO] Tests run: 17, Failures: 0, Errors: 0, Skipped: 0
[INFO]
[INFO] BUILD SUCCESS
```

### Screenshot — test results

> 📸 **[SCREENSHOT REQUIRED]**
> Run `mvn test` and take a screenshot of the terminal showing:
> - The full list of tests running (surefire output)
> - `Tests run: 17, Failures: 0, Errors: 0, Skipped: 0`
> - `BUILD SUCCESS`
>
> Save as `imgs/test-results.png` and replace this block with:
> ```markdown
> ![Test Results](imgs/test-results.png)
> ```

---

## AWS Deployment

### Infrastructure overview

```mermaid
graph LR
    Internet(["🌐 Internet"])

    subgraph AWS["AWS Cloud"]
        subgraph EC2["EC2 Instance  t2.micro\nAmazon Linux 2023"]
            subgraph SG["Security Group"]
                R1["Inbound TCP 8080  0.0.0.0/0"]
                R2["Inbound TCP 22    your IP"]
            end
            JVM["Java 17 JVM\nother-web-server.jar\nport 8080"]
        end
    end

    Internet -->|"HTTP :8080"| SG
    SG --> JVM
```

### Step-by-step deployment

#### 1. Provision an EC2 instance

1. Log into the [AWS Console](https://console.aws.amazon.com/).
2. Go to **EC2 → Launch Instance**.
3. Choose **Amazon Linux 2023** (or Ubuntu 22.04).
4. Select instance type **t2.micro** (free tier eligible).
5. Create or select a key pair — download the `.pem` file.
6. Under **Security Group**, add a custom inbound rule:
   - **Type:** Custom TCP
   - **Port:** 8080
   - **Source:** 0.0.0.0/0
7. Launch the instance.

> 📸 **[SCREENSHOT REQUIRED]**
> Take a screenshot of the **EC2 dashboard** showing your running instance with its public IP address.
> Save as `imgs/aws-ec2-instance.png` and replace this block with:
> ```markdown
> ![EC2 Instance](imgs/aws-ec2-instance.png)
> ```

#### 2. Install Java 17 on the instance

```bash
# Connect via SSH
ssh -i "your-key.pem" ec2-user@<EC2_PUBLIC_IP>

# Amazon Linux 2023
sudo yum install -y java-17-amazon-corretto-headless

# Ubuntu 22.04
# sudo apt-get update && sudo apt-get install -y openjdk-17-jre-headless

# Verify
java -version
```

> 📸 **[SCREENSHOT REQUIRED]**
> Take a screenshot of the terminal showing:
> - The SSH connection to the EC2 instance
> - The output of `java -version` (should show `openjdk 17`)
>
> Save as `imgs/aws-java-version.png` and replace this block with:
> ```markdown
> ![Java version on EC2](imgs/aws-java-version.png)
> ```

#### 3. Build the fat JAR locally

```bash
# On your local machine
cd other-web-server
mvn clean package
ls -lh target/other-web-server-1.0-SNAPSHOT.jar
```

#### 4. Upload the JAR to EC2

```bash
scp -i "your-key.pem" \
    target/other-web-server-1.0-SNAPSHOT.jar \
    ec2-user@<EC2_PUBLIC_IP>:~/other-web-server.jar
```

> 📸 **[SCREENSHOT REQUIRED]**
> Take a screenshot of the terminal showing the `scp` command completing successfully (file size transferred).
> Save as `imgs/aws-scp-upload.png` and replace this block with:
> ```markdown
> ![SCP Upload](imgs/aws-scp-upload.png)
> ```

#### 5. Run the server on EC2

```bash
# On the EC2 instance
java -jar other-web-server.jar
```

Expected output:

```
[MicroSpring] Discovered @RestController: com.cristian.microspring.app.HelloController
[MicroSpring] Discovered @RestController: com.cristian.microspring.app.GreetingController
[MicroSpring] Registered GET /App/  ->  HelloController#index()
[MicroSpring] Registered GET /App/pi  ->  HelloController#pi()
[MicroSpring] Registered GET /App/greeting  ->  GreetingController#greeting()
[MicroSpring] Registered GET /App/counter  ->  GreetingController#counter()
Server listening on http://localhost:8080
```

> 📸 **[SCREENSHOT REQUIRED]**
> Take a screenshot of the EC2 terminal showing the server startup output above — all controllers discovered and registered.
> Save as `imgs/aws-server-startup.png` and replace this block with:
> ```markdown
> ![Server startup on EC2](imgs/aws-server-startup.png)
> ```

#### 6. Verify from a browser

Open the following URLs in your browser (replace `<EC2_PUBLIC_IP>` with the actual IP):

| URL | Expected result |
|-----|----------------|
| `http://<EC2_PUBLIC_IP>:8080/` | Renders `index.html` |
| `http://<EC2_PUBLIC_IP>:8080/App/greeting` | `Hola World!` |
| `http://<EC2_PUBLIC_IP>:8080/App/greeting?name=Cristian` | `Hola Cristian!` |
| `http://<EC2_PUBLIC_IP>:8080/App/pi` | `3.141592653589793` |

---

## Running Evidence

### Local execution

> 📸 **[SCREENSHOT REQUIRED]**
> Run `java -jar target/other-web-server-1.0-SNAPSHOT.jar` locally and take a screenshot of the terminal showing the startup output.
> Save as `imgs/local-startup.png` and replace this block with:
> ```markdown
> ![Local startup](imgs/local-startup.png)
> ```

### Browser — Home page (static HTML)

> 📸 **[SCREENSHOT REQUIRED]**
> Open `http://localhost:8080/` and take a screenshot of the browser showing the `index.html` page rendered with the styled layout.
> Save as `imgs/browser-home.png` and replace this block with:
> ```markdown
> ![Home page](imgs/browser-home.png)
> ```

### Browser — `/App/greeting` (default parameter)

> 📸 **[SCREENSHOT REQUIRED]**
> Open `http://localhost:8080/App/greeting` and take a screenshot of the browser showing `Hola World!`.
> Save as `imgs/browser-greeting-default.png` and replace this block with:
> ```markdown
> ![Greeting default](imgs/browser-greeting-default.png)
> ```

### Browser — `/App/greeting?name=Cristian` (`@RequestParam`)

> 📸 **[SCREENSHOT REQUIRED]**
> Open `http://localhost:8080/App/greeting?name=Cristian` and take a screenshot showing `Hola Cristian!`.
> Save as `imgs/browser-greeting-param.png` and replace this block with:
> ```markdown
> ![Greeting with param](imgs/browser-greeting-param.png)
> ```

### Browser — `/App/pi`

> 📸 **[SCREENSHOT REQUIRED]**
> Open `http://localhost:8080/App/pi` and take a screenshot showing the π value.
> Save as `imgs/browser-pi.png` and replace this block with:
> ```markdown
> ![Pi endpoint](imgs/browser-pi.png)
> ```

### Browser — 404 for unknown route

> 📸 **[SCREENSHOT REQUIRED]**
> Open `http://localhost:8080/App/unknown` and take a screenshot of the browser showing a 404 response.
> Save as `imgs/browser-404.png` and replace this block with:
> ```markdown
> ![404 response](imgs/browser-404.png)
> ```

### AWS — Application running on EC2

> 📸 **[SCREENSHOT REQUIRED]**
> Open `http://<EC2_PUBLIC_IP>:8080/App/greeting?name=Cristian` from your **local browser** (not the EC2 terminal) and take a screenshot showing the response — this proves the server is publicly accessible on AWS.
> Save as `imgs/aws-browser-greeting.png` and replace this block with:
> ```markdown
> ![App on AWS](imgs/aws-browser-greeting.png)
> ```

> 📸 **[SCREENSHOT REQUIRED]**
> Take a screenshot of the EC2 terminal while the server is running and showing incoming request logs as you make requests from your browser, e.g.:
> ```
> [Request] GET /App/greeting?name=Cristian HTTP/1.1
> [Request] GET /App/pi HTTP/1.1
> [Request] GET / HTTP/1.1
> ```
> Save as `imgs/aws-request-logs.png` and replace this block with:
> ```markdown
> ![AWS request logs](imgs/aws-request-logs.png)
> ```

---

*Built for AREP – Distributed Systems · Escuela Colombiana de Ingeniería*
