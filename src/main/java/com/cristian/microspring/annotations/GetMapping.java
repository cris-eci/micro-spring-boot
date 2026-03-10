package com.cristian.microspring.annotations;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Maps an HTTP GET request to a specific handler method inside a
 * {@link RestController} class.
 *
 * <p>The {@link #value()} is the URL path (e.g. {@code "/greeting"}).
 * The endpoint becomes reachable at {@code /App<value>}.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface GetMapping {

    /** URL path for this endpoint (e.g. {@code "/greeting"}). */
    String value();
}
