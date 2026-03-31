package com.scanner.product.model.entity;

import com.scanner.product.model.enums.Category;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.Instant;
import java.util.List;

/**
 * MongoDB document representing a unified scanned product.
 * The barcode is used as the document _id for O(1) cache lookups.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "products")
public class Product {

    /** Barcode string (EAN-13, UPC-A, etc.) used as the primary key. */
    @Id
    @Field("_id")
    private String barcode;

    /** Product display name. */
    private String name;

    /** Brand or manufacturer name. */
    private String brand;

    /** Whether this is a FOOD or COSMETIC product. */
    @Indexed
    private Category category;

    /** Public URL of the product image from OpenFoodFacts/OpenBeautyFacts. */
    private String imageUrl;

    /**
     * AI/community-generated descriptive tags.
     * e.g. ["dark_chocolate", "vegan", "gluten_free"]
     */
    private List<String> tags;

    /** AI-generated health/safety rating. */
    private Rating rating;

    /**
     * List of individual ingredient names parsed from the raw ingredients text.
     * e.g. ["Sugar", "Cocoa butter", "Vanilla extract"]
     */
    private List<String> ingredients;

    /**
     * AI-identified health or safety concerns.
     * e.g. ["High in added sugar", "Contains artificial colouring"]
     */
    private List<String> issues;

    /** Macronutrient breakdown (relevant primarily for FOOD products). */
    private Macros macros;

    /**
     * AI-suggested alternative products.
     * e.g. ["Lindt 85% Dark", "Green & Black's Organic"]
     */
    private List<String> alternatives;

    /** Timestamp of first insertion. Managed automatically by Spring Data auditing. */
    @CreatedDate
    private Instant createdAt;

    /** Timestamp of last update. Managed automatically by Spring Data auditing. */
    @LastModifiedDate
    private Instant updatedAt;
}
