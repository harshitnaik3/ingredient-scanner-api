package com.scanner.product.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.scanner.product.model.enums.Category;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Map;
import java.util.Optional;

/**
 * HTTP client for both OpenFoodFacts and OpenBeautyFacts APIs.
 *
 * <p>Uses two named {@link RestClient} beans, one per domain, selected
 * at runtime based on the product {@link Category}.
 *
 * <p>API endpoint pattern:
 * <pre>GET /api/v2/product/{barcode}.json</pre>
 */
@Slf4j
@Component
public class OpenFoodFactsClient {

    private final RestClient foodClient;
    private final RestClient beautyClient;

    public OpenFoodFactsClient(
            @Qualifier("openFoodFactsRestClient") RestClient foodClient,
            @Qualifier("openBeautyFactsRestClient") RestClient beautyClient) {
        this.foodClient = foodClient;
        this.beautyClient = beautyClient;
    }

    // =========================================================================
    // Public API
    // =========================================================================

    /**
     * Fetches raw product data from the appropriate Open*Facts API.
     *
     * @param barcode  the product barcode (EAN-13, UPC-A, etc.)
     * @param category determines which API to call (FOOD → OpenFoodFacts, COSMETIC → OpenBeautyFacts)
     * @return an Optional containing the parsed response, or empty if the product was not found
     */
    public Optional<OpenFactsResponse> fetchProduct(String barcode, Category category) {
        // Clean barcode — trim whitespace and remove non-digit characters if any
        final String cleanBarcode = barcode != null ? barcode.trim().replaceAll("\\D", "") : null;
        
        if (cleanBarcode == null || cleanBarcode.isBlank()) {
            log.warn("Attempted fetch with null/blank barcode: {}", barcode);
            return Optional.empty();
        }

        RestClient client = (category == Category.COSMETIC) ? beautyClient : foodClient;
        String apiName = (category == Category.COSMETIC) ? "OpenBeautyFacts" : "OpenFoodFacts";

        log.info("[{}] Fetching product barcode={}", apiName, cleanBarcode);

        try {
            OpenFactsApiResponse response = client.get()
                    .uri("/api/v2/product/{barcode}.json", cleanBarcode)
                    .retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> {
                        log.warn("[{}] 4xx for barcode={} status={}", apiName, barcode, res.getStatusCode());
                        // Do not throw — return empty Optional below
                    })
                    .onStatus(HttpStatusCode::is5xxServerError, (req, res) -> {
                        log.error("[{}] 5xx for barcode={} status={}", apiName, barcode, res.getStatusCode());
                    })
                    .body(OpenFactsApiResponse.class);

            if (response == null) {
                log.warn("[{}] Null response body for barcode={}", apiName, cleanBarcode);
                return Optional.empty();
            }

            // status=1 is "found", status=0 is "not found".
            // Some API versions might return status as string or different values; 
            // check for status!=1 specifically.
            if (response.getStatus() == null || response.getStatus() != 1) {
                log.warn("[{}] Product not found or status!=1 (status={}, verbose={}) for barcode={}",
                        apiName, response.getStatus(), response.getStatusVerbose(), cleanBarcode);
                return Optional.empty();
            }

            if (response.getProduct() == null) {
                log.warn("[{}] Response status=1 but 'product' object is missing for barcode={}", 
                        apiName, cleanBarcode);
                return Optional.empty();
            }

            OpenFactsResponse product = response.getProduct();
            product.setBarcode(cleanBarcode); // backfill barcode from path
            return Optional.of(product);

        } catch (RestClientException ex) {
            log.error("[{}] Request failed for barcode={}: {}", apiName, cleanBarcode, ex.getMessage());
            return Optional.empty();
        }
    }

    // =========================================================================
    // Internal response DTOs (private scope — not part of public API surface)
    // =========================================================================

    /** Top-level wrapper returned by Open*Facts v2 API. */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class OpenFactsApiResponse {
        /** 1 = product found, 0 = not found. */
        private Integer status;

        /** Verbose description of the status from the API. */
        @JsonProperty("status_verbose")
        private String statusVerbose;

        /** The nested product object. */
        private OpenFactsResponse product;
    }

    /**
     * Parsed product payload from the Open*Facts API.
     * Only fields we actually need are mapped.
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class OpenFactsResponse {

        /** Set programmatically from the barcode path param (not returned in body). */
        private String barcode;

        @JsonProperty("product_name")
        private String productName;

        @JsonProperty("brands")
        private String brand;

        @JsonProperty("image_front_url")
        private String imageFrontUrl;

        @JsonProperty("image_url")
        private String imageUrl;

        @JsonProperty("ingredients_text")
        private String ingredientsText;

        /** Raw nutriments map keyed by nutrient name (e.g. "energy-kcal_100g"). */
        private Map<String, Object> nutriments;

        // ---- Convenience accessors ----

        public String resolvedImageUrl() {
            return imageFrontUrl != null ? imageFrontUrl : imageUrl;
        }

        public Double getNutrimentDouble(String key) {
            if (nutriments == null) return null;
            Object val = nutriments.get(key);
            if (val instanceof Number n) return n.doubleValue();
            return null;
        }
    }
}
