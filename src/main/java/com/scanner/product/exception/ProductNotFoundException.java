package com.scanner.product.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Thrown when a product cannot be located in either our cache
 * or the external Open*Facts APIs.
 */
@ResponseStatus(HttpStatus.NOT_FOUND)
public class ProductNotFoundException extends RuntimeException {

    public ProductNotFoundException(String barcode) {
        super("Product not found for barcode: " + barcode);
    }
}
