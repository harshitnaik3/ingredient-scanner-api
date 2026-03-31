package com.scanner.product.service;

import com.scanner.product.client.GeminiAiClient;
import com.scanner.product.client.OpenFoodFactsClient;
import com.scanner.product.exception.ProductNotFoundException;
import com.scanner.product.model.ProductDto;
import com.scanner.product.model.ProductMapper;
import com.scanner.product.model.entity.Product;
import com.scanner.product.model.enums.Category;
import com.scanner.product.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * Core business logic for the product scan feature.
 *
 * <h2>Waterfall Logic</h2>
 * <ol>
 *   <li><b>Cache Check</b> — Query MongoDB by barcode. Return immediately on hit.</li>
 *   <li><b>External Fetch</b> — Call the appropriate Open*Facts API (FOOD or COSMETIC).</li>
 *   <li><b>GenAI Enrichment</b> — Send product data to Gemini with a structured prompt
 *       and receive back a {@link GeminiAiClient.GeminiAnalysis}.</li>
 *   <li><b>Unify & Save</b> — Merge the external data with the AI result into a {@link Product}
 *       document, persist it <em>asynchronously</em> to MongoDB, and return the DTO immediately.</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository productRepository;
    private final OpenFoodFactsClient openFoodFactsClient;
    private final GeminiAiClient geminiAiClient;

    // =========================================================================
    // Public API
    // =========================================================================

    /**
     * Retrieves a product by barcode, executing the full waterfall if not cached.
     *
     * @param barcode  the product barcode (e.g. EAN-13 "3017620422003")
     * @param category FOOD or COSMETIC — determines which external API is called
     * @param geminiApiKey the caller's Gemini API key (from X-GenAI-Key header)
     * @return a {@link ProductDto} with all enriched data
     * @throws ProductNotFoundException if the barcode is not found anywhere
     */
    public ProductDto getProduct(String barcode, Category category, String geminiApiKey) {
        final String cleanBarcode = cleanBarcode(barcode);
        log.info("[Service] getProduct barcode={} (cleaned={}) category={}", barcode, cleanBarcode, category);

        // ─────────────────────────────────────────────────────────────────────
        // STEP 1: Cache Check
        // ─────────────────────────────────────────────────────────────────────
        Optional<Product> cached = productRepository.findById(cleanBarcode);
        if (cached.isPresent()) {
            log.info("[Cache HIT] Returning cached product for barcode={}", cleanBarcode);
            return ProductMapper.toDto(cached.get());
        }
        log.info("[Cache MISS] barcode={} not in DB, fetching externally", cleanBarcode);

        // ─────────────────────────────────────────────────────────────────────
        // STEP 2: External Fetch (Open*Facts)
        // ─────────────────────────────────────────────────────────────────────
        OpenFoodFactsClient.OpenFactsResponse externalProduct = openFoodFactsClient
                .fetchProduct(cleanBarcode, category)
                .orElseThrow(() -> new ProductNotFoundException(cleanBarcode));

        log.info("[External] Fetched '{}' by '{}' from external API",
                externalProduct.getProductName(), externalProduct.getBrand());

        // ─────────────────────────────────────────────────────────────────────
        // STEP 3: GenAI Enrichment via Gemini
        // ─────────────────────────────────────────────────────────────────────
        GeminiAiClient.GeminiAnalysis aiAnalysis = null;
        if (geminiApiKey != null && !geminiApiKey.isBlank()) {
            aiAnalysis = geminiAiClient.analyzeProduct(
                    externalProduct.getProductName(),
                    externalProduct.getIngredientsText(),
                    externalProduct.getNutriments(),
                    geminiApiKey
            ).orElse(null);

            if (aiAnalysis != null) {
                log.info("[Gemini] Analysis complete — rating={}/{} issues={}",
                        aiAnalysis.getRatingScore(), aiAnalysis.getRatingLabel(),
                        aiAnalysis.getIssues() != null ? aiAnalysis.getIssues().size() : 0);
            } else {
                log.warn("[Gemini] Analysis returned empty — proceeding without AI enrichment");
            }
        } else {
            log.warn("[Gemini] No API key provided — skipping AI enrichment");
        }

        // ─────────────────────────────────────────────────────────────────────
        // STEP 4: Unify & Save (async persist, sync DTO return)
        // ─────────────────────────────────────────────────────────────────────
        Product product = buildProduct(cleanBarcode, category, externalProduct, aiAnalysis);
        saveAsync(product); // fire-and-forget; do NOT block the response

        log.info("[Unified] Returning enriched ProductDto for barcode={}", cleanBarcode);
        return ProductMapper.toDto(product);
    }

    /**
     * Deletes a cached product by barcode.
     *
     * @param barcode the product barcode to delete
     * @throws ProductNotFoundException if the barcode does not exist in the database
     */
    public void deleteProduct(String barcode) {
        final String cleanBarcode = cleanBarcode(barcode);
        if (!productRepository.existsById(cleanBarcode)) {
            throw new ProductNotFoundException(cleanBarcode);
        }
        productRepository.deleteById(cleanBarcode);
        log.info("[DB] Deleted product for barcode={}", cleanBarcode);
    }

    /**
     * Updates an existing product in the database.
     *
     * @param barcode the product barcode to update
     * @param dto the data to update
     * @return the updated ProductDto
     * @throws ProductNotFoundException if the barcode does not exist in the database
     */
    public ProductDto updateProduct(String barcode, ProductDto dto) {
        final String cleanBarcode = cleanBarcode(barcode);
        Product existing = productRepository.findById(cleanBarcode)
                .orElseThrow(() -> new ProductNotFoundException(cleanBarcode));

        existing.setName(dto.getName());
        existing.setBrand(dto.getBrand());
        existing.setCategory(dto.getCategory());
        existing.setImageUrl(dto.getImageUrl());
        existing.setTags(dto.getTags());
        existing.setRating(dto.getRating());
        existing.setIngredients(dto.getIngredients());
        existing.setIssues(dto.getIssues());
        existing.setMacros(dto.getMacros());
        existing.setAlternatives(dto.getAlternatives());

        Product saved = productRepository.save(existing);
        log.info("[DB] Updated product for barcode={}", cleanBarcode);
        return ProductMapper.toDto(saved);
    }

    private String cleanBarcode(String barcode) {
        if (barcode == null) return null;
        return barcode.trim().replaceAll("\\D", "");
    }

    // =========================================================================
    // Private helpers
    // =========================================================================

    /**
     * Merges external API data and AI analysis into a unified {@link Product} entity.
     */
    private Product buildProduct(
            String barcode,
            Category category,
            OpenFoodFactsClient.OpenFactsResponse external,
            GeminiAiClient.GeminiAnalysis ai) {

        Product.ProductBuilder builder = Product.builder()
                .barcode(barcode)
                .name(external.getProductName())
                .brand(external.getBrand())
                .category(category)
                .imageUrl(external.resolvedImageUrl())
                .ingredients(ProductMapper.parseIngredients(external.getIngredientsText()))
                .macros(ProductMapper.buildMacros(
                        external.getNutrimentDouble("energy-kcal_100g"),
                        external.getNutrimentDouble("proteins_100g"),
                        external.getNutrimentDouble("carbohydrates_100g"),
                        external.getNutrimentDouble("fat_100g")
                ));

        // Overlay AI fields when available
        if (ai != null) {
            builder
                    .rating(ProductMapper.buildRating(ai.getRatingScore(), ai.getRatingLabel()))
                    .issues(ai.getIssues() != null ? ai.getIssues() : List.of())
                    .tags(ai.getTags() != null ? ai.getTags() : List.of())
                    .alternatives(ai.getSuggestedAlternatives() != null ? ai.getSuggestedAlternatives() : List.of());
        } else {
            builder
                    .issues(List.of())
                    .tags(List.of())
                    .alternatives(List.of());
        }

        return builder.build();
    }

    /**
     * Persists (or upserts) a product to MongoDB asynchronously.
     * Annotated with {@code @Async} so it runs on a separate thread pool
     * and does NOT block the HTTP response thread.
     */
    @Async
    protected void saveAsync(Product product) {
        try {
            productRepository.save(product);
            log.info("[DB] Async save complete for barcode={}", product.getBarcode());
        } catch (Exception ex) {
            log.error("[DB] Async save failed for barcode={}: {}", product.getBarcode(), ex.getMessage());
        }
    }
}
