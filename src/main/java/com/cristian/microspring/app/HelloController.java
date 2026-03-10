package com.cristian.microspring.app;

import com.cristian.microspring.annotations.GetMapping;
import com.cristian.microspring.annotations.RestController;

/**
 * Simple REST controller that demonstrates plain {@link GetMapping} endpoints
 * with no query parameters.
 */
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
