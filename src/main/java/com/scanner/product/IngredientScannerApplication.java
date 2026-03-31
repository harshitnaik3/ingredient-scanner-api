package com.scanner.product;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point for the Ingredient Scanner API.
 *
 * <p>Bootstraps the Spring context, which includes:
 * <ul>
 *   <li>Auto-configuration of Spring Web (DispatcherServlet, embedded Tomcat)</li>
 *   <li>Auto-configuration of Spring Data MongoDB</li>
 *   <li>{@code @EnableAsync} and {@code @EnableMongoAuditing} via {@link com.scanner.product.config.AppConfig}</li>
 * </ul>
 */
@SpringBootApplication
public class IngredientScannerApplication {

    public static void main(String[] args) {
        SpringApplication.run(IngredientScannerApplication.class, args);
    }
}
