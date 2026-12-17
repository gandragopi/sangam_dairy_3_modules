package com.sangam.sangamdairybackend.dto;

import com.sangam.sangamdairybackend.entity.Product;

public record ProductRequest(
        Long id,
        String name,
        String category,
        String packSize,
        Double price,
        Integer stockQuantity,
        Boolean active,
        String description,
        String image,
        String fat,
        String snf,
        String shelfLife,
        String storage,
        String variants) {

    public Product toProduct() {

        Product product = new Product();

        product.setId(id);
        product.setName(name);
        product.setCategory(category);
        product.setPackSize(packSize);
        product.setPrice(price);

        // Preserve null request values.
        // Creation defaults are applied by the controller.
        product.setStockQuantity(stockQuantity);
        product.setActive(active);

        product.setDescription(description);
        product.setImage(image);
        product.setFat(fat);
        product.setSnf(snf);
        product.setShelfLife(shelfLife);
        product.setStorage(storage);
        product.setVariants(variants);

        return product;
    }
}