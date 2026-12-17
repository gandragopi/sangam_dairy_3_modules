package com.sangam.sangamdairybackend.dto;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import com.sangam.sangamdairybackend.entity.Product;

public final class ProductUpdateRequest {

    private Long id;
    private String name;
    private String category;
    private String packSize;
    private Double price;
    private Integer stockQuantity;
    private Boolean active;

    private String description;
    private String image;
    private String fat;
    private String snf;
    private String shelfLife;
    private String storage;
    private String variants;

    private boolean descriptionProvided;
    private boolean imageProvided;
    private boolean fatProvided;
    private boolean snfProvided;
    private boolean shelfLifeProvided;
    private boolean storageProvided;
    private boolean variantsProvided;

    public void setId(Long id) {
        this.id = id;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public void setPackSize(String packSize) {
        this.packSize = packSize;
    }

    public void setPrice(Double price) {
        this.price = price;
    }

    public void setStockQuantity(Integer stockQuantity) {
        this.stockQuantity = stockQuantity;
    }

    public void setActive(Boolean active) {
        this.active = active;
    }

    @JsonSetter(value = "description", nulls = Nulls.SET)
    public void setDescription(String description) {
        this.description = description;
        this.descriptionProvided = true;
    }

    @JsonSetter(value = "image", nulls = Nulls.SET)
    public void setImage(String image) {
        this.image = image;
        this.imageProvided = true;
    }

    @JsonSetter(value = "fat", nulls = Nulls.SET)
    public void setFat(String fat) {
        this.fat = fat;
        this.fatProvided = true;
    }

    @JsonSetter(value = "snf", nulls = Nulls.SET)
    public void setSnf(String snf) {
        this.snf = snf;
        this.snfProvided = true;
    }

    @JsonSetter(value = "shelfLife", nulls = Nulls.SET)
    public void setShelfLife(String shelfLife) {
        this.shelfLife = shelfLife;
        this.shelfLifeProvided = true;
    }

    @JsonSetter(value = "storage", nulls = Nulls.SET)
    public void setStorage(String storage) {
        this.storage = storage;
        this.storageProvided = true;
    }

    @JsonSetter(value = "variants", nulls = Nulls.SET)
    public void setVariants(String variants) {
        this.variants = variants;
        this.variantsProvided = true;
    }

    public boolean descriptionProvided() {
        return descriptionProvided;
    }

    public boolean imageProvided() {
        return imageProvided;
    }

    public boolean fatProvided() {
        return fatProvided;
    }

    public boolean snfProvided() {
        return snfProvided;
    }

    public boolean shelfLifeProvided() {
        return shelfLifeProvided;
    }

    public boolean storageProvided() {
        return storageProvided;
    }

    public boolean variantsProvided() {
        return variantsProvided;
    }

    public Product toProduct() {

        Product product = new Product();

        product.setId(id);
        product.setName(name);
        product.setCategory(category);
        product.setPackSize(packSize);
        product.setPrice(price);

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
