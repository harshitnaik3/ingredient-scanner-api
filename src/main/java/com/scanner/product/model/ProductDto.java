package com.scanner.product.model;

import com.scanner.product.model.entity.Macros;
import com.scanner.product.model.entity.Rating;
import com.scanner.product.model.enums.Category;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/**
 * Data Transfer Object returned to API consumers.
 * Mirrors the Product entity but shields internal fields.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductDto {

    private String barcode;
    private String name;
    private String brand;
    private Category category;
    private String imageUrl;
    private List<String> tags;
    private Rating rating;
    private List<String> ingredients;
    private List<String> issues;
    private Macros macros;
    private List<String> alternatives;
    private Instant createdAt;
    private Instant updatedAt;
}
