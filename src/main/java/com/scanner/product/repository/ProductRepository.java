package com.scanner.product.repository;

import com.scanner.product.model.entity.Product;
import com.scanner.product.model.enums.Category;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Spring Data MongoDB repository for {@link Product} documents.
 * The ID type is String because we use the barcode directly as _id.
 */
@Repository
public interface ProductRepository extends MongoRepository<Product, String> {

    /**
     * Find all products belonging to a given category.
     *
     * @param category FOOD or COSMETIC
     * @return list of matching products
     */
    List<Product> findByCategory(Category category);

    /**
     * Check existence without loading the full document.
     *
     * @param barcode the product barcode
     * @return true if a document with this barcode exists
     */
    boolean existsByBarcode(String barcode);
}
