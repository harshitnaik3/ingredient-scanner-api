package com.scanner.product.model.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Embedded document holding the AI-generated product rating.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Rating {

    /** Numeric score between 1.0 (worst) and 5.0 (best). */
    private Double score;

    /** Human-readable label, e.g. "Good", "Poor", "Excellent". */
    private String label;
}
