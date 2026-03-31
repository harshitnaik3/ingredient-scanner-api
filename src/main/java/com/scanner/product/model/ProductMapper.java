package com.scanner.product.model;

import com.scanner.product.model.entity.Macros;
import com.scanner.product.model.entity.Product;
import com.scanner.product.model.entity.Rating;

import java.util.Arrays;
import java.util.List;

/**
 * Utility class for mapping between Product entity and ProductDto.
 * Static methods only — not a Spring Bean.
 */
public final class ProductMapper {

    private ProductMapper() {}

    /**
     * Converts a Product MongoDB document to a ProductDto for API responses.
     */
    public static ProductDto toDto(Product product) {
        return ProductDto.builder()
                .barcode(product.getBarcode())
                .name(product.getName())
                .brand(product.getBrand())
                .category(product.getCategory())
                .imageUrl(product.getImageUrl())
                .tags(product.getTags())
                .rating(product.getRating())
                .ingredients(product.getIngredients())
                .issues(product.getIssues())
                .macros(product.getMacros())
                .alternatives(product.getAlternatives())
                .createdAt(product.getCreatedAt())
                .updatedAt(product.getUpdatedAt())
                .build();
    }

    /**
     * Converts a ProductDto back to a Product entity (used for upsert scenarios).
     */
    public static Product toEntity(ProductDto dto) {
        return Product.builder()
                .barcode(dto.getBarcode())
                .name(dto.getName())
                .brand(dto.getBrand())
                .category(dto.getCategory())
                .imageUrl(dto.getImageUrl())
                .tags(dto.getTags())
                .rating(dto.getRating())
                .ingredients(dto.getIngredients())
                .issues(dto.getIssues())
                .macros(dto.getMacros())
                .alternatives(dto.getAlternatives())
                .build();
    }

    /**
     * Splits a raw ingredients string (comma/period-separated) into a List.
     * OpenFoodFacts returns a single string like "Sugar, Cocoa butter, Vanilla."
     */
    public static List<String> parseIngredients(String rawText) {
        if (rawText == null || rawText.isBlank()) return List.of();
        return Arrays.stream(rawText.split("[,;.]+"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    /**
     * Maps OpenFoodFacts nutriments map keys to our Macros object.
     *
     * @param energyKcal   energy-kcal_100g value
     * @param proteins     proteins_100g value
     * @param carbohydrates carbohydrates_100g value
     * @param fat           fat_100g value
     */
    public static Macros buildMacros(Double energyKcal, Double proteins, Double carbohydrates, Double fat) {
        return Macros.builder()
                .calories(energyKcal)
                .protein(proteins)
                .carbs(carbohydrates)
                .fat(fat)
                .build();
    }

    public static Rating buildRating(Double score, String label) {
        return Rating.builder()
                .score(score)
                .label(label)
                .build();
    }
}
