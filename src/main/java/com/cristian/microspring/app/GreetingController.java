package com.cristian.microspring.app;

import com.cristian.microspring.annotations.GetMapping;
import com.cristian.microspring.annotations.RequestParam;
import com.cristian.microspring.annotations.RestController;

import java.util.concurrent.atomic.AtomicLong;

/**
 * REST controller that demonstrates {@link RequestParam} usage.
 *
 * <p>Example calls:
 * <ul>
 *   <li>{@code GET /App/greeting}              → "Hola World"</li>
 *   <li>{@code GET /App/greeting?name=Cristian} → "Hola Cristian"</li>
 *   <li>{@code GET /App/counter}               → monotonically increasing integer</li>
 * </ul>
 */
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
