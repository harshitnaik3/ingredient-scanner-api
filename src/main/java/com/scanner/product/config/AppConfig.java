package com.scanner.product.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.config.EnableMongoAuditing;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.web.client.RestClient;

/**
 * Central application configuration.
 *
 * <p>Registers:
 * <ul>
 *   <li>Two named {@link RestClient} beans — one for food, one for beauty.</li>
 *   <li>One for the Gemini generative language API.</li>
 * </ul>
 *
 * <p>Also enables MongoDB auditing (populates {@code createdAt}/{@code updatedAt})
 * and Spring's {@code @Async} support for fire-and-forget DB writes.
 */
@Configuration
@EnableMongoAuditing
@EnableAsync
public class AppConfig {

    @Value("${app.external.openfoodfacts.base-url}")
    private String openFoodFactsBaseUrl;

    @Value("${app.external.openbeautyfacts.base-url}")
    private String openBeautyFactsBaseUrl;

    @Value("${app.external.gemini.base-url}")
    private String geminiBaseUrl;

    // -------------------------------------------------------------------------
    // RestClient beans
    // -------------------------------------------------------------------------

    /**
     * RestClient pre-configured for the OpenFoodFacts public API.
     */
    @Bean("openFoodFactsRestClient")
    public RestClient openFoodFactsRestClient() {
        return RestClient.builder()
                .baseUrl(openFoodFactsBaseUrl)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader(HttpHeaders.USER_AGENT, "IngredientScanner/1.0 (contact@yourdomain.com)")
                .build();
    }

    /**
     * RestClient pre-configured for the OpenBeautyFacts public API.
     */
    @Bean("openBeautyFactsRestClient")
    public RestClient openBeautyFactsRestClient() {
        return RestClient.builder()
                .baseUrl(openBeautyFactsBaseUrl)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader(HttpHeaders.USER_AGENT, "IngredientScanner/1.0 (contact@yourdomain.com)")
                .build();
    }

    /**
     * Base RestClient for the Google Gemini REST API.
     * The actual API key is injected per-request from the HTTP header.
     */
    @Bean("geminiRestClient")
    public RestClient geminiRestClient() {
        return RestClient.builder()
                .baseUrl(geminiBaseUrl)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }
}
