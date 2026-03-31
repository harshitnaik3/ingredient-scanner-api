package com.scanner.product.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * HTTP client for the Google Gemini Generative Language REST API.
 *
 * <p>
 * Calls the {@code generateContent} endpoint with a single structured prompt
 * and extracts the JSON analysis from the model's text response.
 *
 * <p>
 * The API key is provided per-request via the {@code key} query parameter,
 * forwarded directly from the caller's {@code X-GenAI-Key} HTTP header.
 */
@Slf4j
@Component
public class GeminiAiClient {

    private final RestClient restClient;

    @Value("${app.external.gemini.model:gemini-1.5-flash}")
    private String model;

    public GeminiAiClient(@Qualifier("geminiRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    // =========================================================================
    // Public API
    // =========================================================================

    /**
     * Sends product information to Gemini and returns the parsed AI analysis.
     *
     * @param productName     the product display name
     * @param ingredientsText the raw ingredients text string
     * @param nutriments      the raw nutriments map from OpenFoodFacts
     * @param apiKey          Gemini API key from the request's X-GenAI-Key header
     * @return Optional with {@link GeminiAnalysis}, or empty if the call fails/is
     *         ambiguous
     */
    public Optional<GeminiAnalysis> analyzeProduct(
            String productName,
            String ingredientsText,
            Map<String, Object> nutriments,
            String apiKey) {

        String prompt = buildPrompt(productName, ingredientsText, nutriments);
        log.info("[Gemini] Sending analyze request for product='{}'", productName);
        log.debug("[Gemini] Prompt: {}", prompt);

        GeminiRequest requestBody = buildGeminiRequest(prompt);

        try {
            GeminiApiResponse response = restClient.post()
                    .uri("/v1beta/models/{model}:generateContent?key={key}", model, apiKey)
                    .body(requestBody)
                    .retrieve()
                    .body(GeminiApiResponse.class);

            return extractAnalysis(response);

        } catch (RestClientException ex) {
            log.error("[Gemini] Request failed: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    // =========================================================================
    // Private helpers
    // =========================================================================

    private String buildPrompt(String productName, String ingredientsText, Map<String, Object> nutriments) {
        return """
                Act as an expert product analyzer specializing in nutrition and cosmetic toxicology.
                Analyze the provided product data and evaluate its health and safety profile.

                SCORING RULES:
                1. Scale: 1.0 (Harmful/Ultra-processed) to 5.0 (Clean/Healthy). Start at 5.0 and deduct.
                2. For FOOD (if Nutriments are present): Deduct points for high added sugar, high sodium, trans fats, artificial preservatives, or synthetic dyes.
                3. For COSMETICS (if Nutriments are mostly empty/null): Deduct points for known irritants, endocrine disruptors (e.g., parabens, phthalates), harsh sulfates (e.g., SLS/SLES), or synthetic fragrances.

                STRICT CONSTRAINTS (MANDATORY):
                - "rating_score", "rating_label", and "tags" MUST NEVER be null or empty.
                - If data is completely missing or you cannot determine a score, you MUST default to: rating_score: 3.0, rating_label: "Moderate", and tags: ["uncategorized", "needs_review"].
                - The "tags" array MUST contain at least one string.

                Return ONLY a valid, syntax-correct JSON object. Every string must be properly quoted and every array element separated by a comma. Do not split strings across newlines. Use the following schema:
                {
                  "rating_score": <double, MANDATORY, CANNOT BE NULL>,
                  "rating_label": <string, MANDATORY, ONLY use: "Excellent", "Good", "Moderate", "Poor", "Harmful">,
                  "issues": [<string array, specific concise warnings, e.g., "Contains SLS", "High in sugar">],
                  "tags": [<string array, MANDATORY, AT LEAST 1 ITEM, e.g., "vegan", "cleanser">],
                  "suggested_alternatives": [<string array, 2 generic healthier/safer product types>]
                }

                Product Name: %s
                Ingredients: %s
                Nutriments: %s
                """
                .formatted(
                        (productName != null && !productName.isBlank()) ? productName : "Unknown",
                        (ingredientsText != null && !ingredientsText.isBlank()) ? ingredientsText : "Unknown",
                        (nutriments != null && !nutriments.isEmpty()) ? nutriments.toString() : "None");
    }

    private GeminiRequest buildGeminiRequest(String prompt) {
        GeminiRequest.Part part = new GeminiRequest.Part(prompt);
        GeminiRequest.Content content = new GeminiRequest.Content(List.of(part));

        GeminiRequest.GenerationConfig config = new GeminiRequest.GenerationConfig(
                "application/json", // responseMimeType
                0.2 // temperature — low for deterministic JSON
        );

        return new GeminiRequest(List.of(content), config);
    }

    private Optional<GeminiAnalysis> extractAnalysis(GeminiApiResponse response) {
        if (response == null
                || response.getCandidates() == null
                || response.getCandidates().isEmpty()) {
            log.warn("[Gemini] Empty or null response");
            return Optional.empty();
        }

        try {
            String text = response.getCandidates().get(0)
                    .getContent()
                    .getParts().get(0)
                    .getText();

            log.debug("[Gemini] Raw response text: {}", text);

            // Strip potential markdown code fences just in case
            String cleaned = text.replaceAll("```json", "").replaceAll("```", "").trim();

            // Handle potential array response
            if (cleaned.startsWith("[") && cleaned.endsWith("]")) {
                cleaned = cleaned.substring(1, cleaned.length() - 1).trim();
            }

            log.info("[Gemini] Cleaned JSON to parse: {}", cleaned);

            // Attempt to repair common malformed JSON
            cleaned = repairJson(cleaned);

            // Deserialize directly into GeminiAnalysis record
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            mapper.configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
            GeminiAnalysis analysis = mapper.readValue(cleaned, GeminiAnalysis.class);
            return Optional.of(analysis);

        } catch (Exception ex) {
            log.error("[Gemini] Failed to parse response JSON: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Attempts to fix common JSON syntax errors produced by LLMs.
     * e.g., missing commas between array items, trailing commas, or misplaced quotes.
     */
    private String repairJson(String json) {
        if (json == null || json.isBlank()) return json;

        // 1. Fix missing commas between quoted strings in arrays: "Item 1" "Item 2" -> "Item 1", "Item 2"
        // This targets: "<quote> <whitespace> <quote>"
        json = json.replaceAll("(?<=\")\\s+(?=\")", ", ");

        // 2. Fix missing commas between a quote and a newline followed by a quote
        // This targets: "<quote> <optional whitespace> <newline> <optional whitespace> <quote>"
        json = json.replaceAll("(?<=\")\\s*\\n\\s*(?=\")", ", \n");

        // 3. Fix cases where a string was split across lines without a comma or opening quote
        // i.e., "First part" \n Generic Continuation"
        // This is tricky, but let's try to fix "..." \n [word]...":
        // Look for: Quote, Whitespace, Newline, Whitespace, Word, ..., Quote
        // This might be too aggressive, but in the specific case from the logs:
        // "Contains refined palmolein oil" \n generously used"
        // We'll try to join them if there's no comma.
        json = json.replaceAll("(?<=\")\\s*\\n\\s*([^\",\\]}]+)\"", " $1\"");

        return json;
    }

    // =========================================================================
    // Internal request/response POJOs
    // =========================================================================

    /** Root request body sent to Gemini's generateContent endpoint. */
    record GeminiRequest(
            List<Content> contents,
            @JsonProperty("generationConfig") GenerationConfig generationConfig) {
        record Content(List<Part> parts) {
        }

        record Part(String text) {
        }

        record GenerationConfig(
                @JsonProperty("response_mime_type") String responseMimeType,
                double temperature) {
        }
    }

    /** Top-level API response wrapper. */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GeminiApiResponse {
        private List<Candidate> candidates;

        @Data
        @JsonIgnoreProperties(ignoreUnknown = true)
        public static class Candidate {
            private GeminiContent content;

            @Data
            @JsonIgnoreProperties(ignoreUnknown = true)
            public static class GeminiContent {
                private List<GeminiPart> parts;
            }

            @Data
            @JsonIgnoreProperties(ignoreUnknown = true)
            public static class GeminiPart {
                private String text;
            }
        }
    }

    /**
     * The structured AI analysis returned by Gemini, deserialized from the model's
     * JSON text.
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GeminiAnalysis {

        @JsonProperty("rating_score")
        private Double ratingScore;

        @JsonProperty("rating_label")
        private String ratingLabel;

        private List<String> issues;
        private List<String> tags;

        @JsonProperty("suggested_alternatives")
        private List<String> suggestedAlternatives;
    }
}
