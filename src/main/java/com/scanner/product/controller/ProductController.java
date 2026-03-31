package com.scanner.product.controller;

import com.scanner.product.model.ProductDto;
import com.scanner.product.model.enums.Category;
import com.scanner.product.service.ProductService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller exposing the Product Ingredient Scanner public API.
 *
 * <h2>Endpoints</h2>
 * <pre>
 * GET /api/v1/products/{barcode}?category={FOOD|COSMETIC}
 *   Headers:
 *     X-GenAI-Key: &lt;your-gemini-api-key&gt;
 * </pre>
 *
 * <p>The {@code category} query parameter defaults to {@link Category#FOOD}
 * so callers that don't specify it get OpenFoodFacts behaviour.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
public class ProductController {

    /** Header name for the caller-supplied Gemini API key. */
    public static final String GENAI_KEY_HEADER = "X-GenAI-Key";

    private final ProductService productService;

    // =========================================================================
    // Endpoints
    // =========================================================================

    /**
     * Scans a product by barcode and returns enriched nutritional / safety data.
     *
     * @param barcode    path variable — EAN-13, UPC-A, or equivalent barcode string
     * @param category   query param — FOOD (default) or COSMETIC
     * @param geminiKey  {@value #GENAI_KEY_HEADER} header — Gemini API key for AI enrichment
     * @return 200 with {@link ProductDto}, 404 if not found
     */
    @GetMapping("/{barcode}")
    public ResponseEntity<ProductDto> getProduct(
            @PathVariable String barcode,
            @RequestParam(name = "category", defaultValue = "FOOD") Category category,
            @RequestHeader(name = GENAI_KEY_HEADER, required = false) String geminiKey) {

        log.info("[API] GET /api/v1/products/{} category={} hasGeminiKey={}",
                barcode, category, geminiKey != null && !geminiKey.isBlank());

        if (barcode == null || barcode.isBlank()) {
            throw new IllegalArgumentException("Barcode must not be blank");
        }

        ProductDto product = productService.getProduct(barcode, category, geminiKey);
        return ResponseEntity.ok(product);
    }

    /**
     * Deletes a product from the database by its barcode.
     *
     * @param barcode path variable — the barcode of the product to delete
     * @return 204 No Content on success, 404 if not found
     */
    @DeleteMapping("/{barcode}")
    public ResponseEntity<Void> deleteProduct(@PathVariable String barcode) {
        log.info("[API] DELETE /api/v1/products/{}", barcode);

        if (barcode == null || barcode.isBlank()) {
            throw new IllegalArgumentException("Barcode must not be blank");
        }

        productService.deleteProduct(barcode);
        return ResponseEntity.noContent().build();
    }

    /**
     * Updates an existing product in the database.
     *
     * @param barcode path variable — the barcode of the product to update
     * @param productDto the updated product data
     * @return 200 with the updated {@link ProductDto}, 404 if not found
     */
    @PutMapping("/{barcode}")
    public ResponseEntity<ProductDto> updateProduct(
            @PathVariable String barcode,
            @RequestBody ProductDto productDto) {
        log.info("[API] PUT /api/v1/products/{}", barcode);

        if (barcode == null || barcode.isBlank()) {
            throw new IllegalArgumentException("Barcode must not be blank");
        }

        ProductDto updated = productService.updateProduct(barcode, productDto);
        return ResponseEntity.ok(updated);
    }
}
