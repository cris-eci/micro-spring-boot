package com.cristian.microspring.annotations;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Binds a method parameter to a query-string parameter in an HTTP request.
 *
 * <p>Example usage:
 * <pre>
 *   &#64;GetMapping("/greeting")
 *   public String greeting(@RequestParam(value = "name", defaultValue = "World") String name) {
 *       return "Hola " + name;
 *   }
 * </pre>
 * If the query string does not contain the parameter, {@link #defaultValue()} is used.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PARAMETER)
public @interface RequestParam {

    /** Name of the query-string parameter to bind. */
    String value();

    /** Value to use when the parameter is absent from the request. */
    String defaultValue() default "";
}
