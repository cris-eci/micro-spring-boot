package com.cristian.microspring;

import com.cristian.microspring.annotations.GetMapping;
import com.cristian.microspring.annotations.RequestParam;
import com.cristian.microspring.annotations.RestController;
import com.cristian.microspring.server.HttpRequest;
import com.cristian.microspring.server.HttpServer;

import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.net.URL;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * MicroSpringBoot – IoC framework entry point.
 *
 * <p>Startup modes:
 * <ol>
 *   <li><b>Auto-scan (default)</b> – scans the entire classpath for classes
 *       annotated with {@link RestController} and registers their
 *       {@link GetMapping} methods automatically.</li>
 *   <li><b>Explicit class</b> – pass a fully qualified class name as the first
 *       argument, e.g.
 *       {@code java -jar app.jar com.cristian.microspring.app.GreetingController}</li>
 * </ol>
 *
 * <p>REST endpoints are served under the {@code /App} prefix, static files are
 * served from {@code /webroot/public} on the classpath.
 */
public class MicroSpringBoot {

    public static void main(String[] args) throws Exception {
        MicroSpringBoot framework = new MicroSpringBoot();

        List<Class<?>> controllers;
        if (args.length > 0) {
            // Explicit class supplied on the command line
            controllers = new ArrayList<>();
            for (String className : args) {
                Class<?> cls = Class.forName(className);
                controllers.add(cls);
                System.out.println("[MicroSpring] Loaded explicit controller: " + className);
            }
        } else {
            // Auto-scan the classpath
            controllers = framework.scanClasspath();
            System.out.println("[MicroSpring] Found " + controllers.size() + " @RestController(s).");
        }

        framework.registerRoutes(controllers);

        HttpServer.staticfiles("/webroot/public");
        HttpServer.start();
    }

    // -------------------------------------------------------------------------
    // Classpath scanning
    // -------------------------------------------------------------------------

    /**
     * Scans all entries on the current classpath (directories and JARs) and
     * returns every class annotated with {@link RestController}.
     */
    List<Class<?>> scanClasspath() {
        List<Class<?>> result = new ArrayList<>();

        // 1. Scan directories listed in java.class.path
        String classpathProp = System.getProperty("java.class.path");
        if (classpathProp != null) {
            for (String entry : classpathProp.split(File.pathSeparator)) {
                File f = new File(entry);
                if (f.isDirectory()) {
                    scanDirectory(f, f.toPath(), result);
                }
                // JARs on the class.path are handled below via getProtectionDomain
            }
        }

        // 2. Also scan the JAR that contains MicroSpringBoot itself (fat JAR case)
        try {
            URL location = MicroSpringBoot.class.getProtectionDomain()
                    .getCodeSource().getLocation();
            String locationPath = location.getPath();
            if (locationPath.endsWith(".jar")) {
                scanJar(locationPath, result);
            }
        } catch (Exception ignored) {
            // ProtectionDomain unavailable in some environments
        }

        return result;
    }

    /** Recursively walks a directory and loads each {@code .class} file. */
    private void scanDirectory(File dir, Path root, List<Class<?>> result) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) {
                scanDirectory(f, root, result);
            } else if (f.getName().endsWith(".class")) {
                String relative = root.relativize(f.toPath()).toString();
                String className = relative
                        .replace(File.separatorChar, '.')
                        .replace(".class", "");
                tryLoadController(className, result);
            }
        }
    }

    /** Walks a JAR file and loads each {@code .class} entry. */
    private void scanJar(String jarPath, List<Class<?>> result) {
        try (JarFile jar = new JarFile(jarPath)) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName();
                if (name.endsWith(".class") && !name.contains("$")) {
                    String className = name.replace('/', '.').replace(".class", "");
                    tryLoadController(className, result);
                }
            }
        } catch (Exception ignored) {
            // Unreadable JAR – skip
        }
    }

    /** Loads a class by name and adds it to the list if it has {@link RestController}. */
    private void tryLoadController(String className, List<Class<?>> result) {
        try {
            Class<?> cls = Class.forName(className);
            if (cls.isAnnotationPresent(RestController.class)) {
                result.add(cls);
                System.out.println("[MicroSpring] Discovered @RestController: " + className);
            }
        } catch (Throwable ignored) {
            // Class not loadable (dependency missing, etc.) – skip
        }
    }

    // -------------------------------------------------------------------------
    // Route registration via reflection
    // -------------------------------------------------------------------------

    /**
     * For every discovered controller, instantiates it and registers each
     * {@link GetMapping} method as an HTTP route in {@link HttpServer}.
     */
    void registerRoutes(List<Class<?>> controllers) throws Exception {
        for (Class<?> cls : controllers) {
            Object instance = cls.getDeclaredConstructor().newInstance();
            for (Method method : cls.getDeclaredMethods()) {
                if (!method.isAnnotationPresent(GetMapping.class)) continue;

                String path = method.getAnnotation(GetMapping.class).value();
                method.setAccessible(true);

                // Capture loop variables for the lambda
                Method  m   = method;
                Object  obj = instance;

                HttpServer.get(path, (req, res) -> {
                    try {
                        Object[] methodArgs = resolveArgs(m, req);
                        Object   returnVal  = m.invoke(obj, methodArgs);
                        return returnVal != null ? returnVal.toString() : "";
                    } catch (Exception e) {
                        throw new RuntimeException("Error invoking " + m.getName(), e);
                    }
                });

                System.out.println("[MicroSpring] Registered GET /App" + path
                        + "  ->  " + cls.getSimpleName() + "#" + method.getName() + "()");
            }
        }
    }

    /**
     * Resolves the argument array for a reflective method invocation by
     * matching each parameter's {@link RequestParam} annotation against the
     * incoming query parameters.
     *
     * <p>Only {@code String} parameters are supported (per specification).
     */
    private Object[] resolveArgs(Method method, HttpRequest req) {
        Parameter[] params = method.getParameters();
        Object[] args = new Object[params.length];
        for (int i = 0; i < params.length; i++) {
            RequestParam rp = params[i].getAnnotation(RequestParam.class);
            if (rp != null) {
                String val = req.getValues(rp.value());
                args[i] = val.isEmpty() ? rp.defaultValue() : val;
            } else {
                args[i] = null;
            }
        }
        return args;
    }
}
