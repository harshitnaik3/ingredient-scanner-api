package com.scanner.product.model.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Embedded document holding macronutrient information.
 * All values are expressed per 100g/100ml unless otherwise defined.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Macros {

    /** Calories in kcal. */
    private Double calories;

    /** Protein in grams. */
    private Double protein;

    /** Carbohydrates in grams. */
    private Double carbs;

    /** Fat in grams. */
    private Double fat;
}
