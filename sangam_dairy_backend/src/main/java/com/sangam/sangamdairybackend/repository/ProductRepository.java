package com.sangam.sangamdairybackend.repository;

import com.sangam.sangamdairybackend.entity.Product;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

@SuppressWarnings("all")
public interface ProductRepository
        extends JpaRepository<Product, Long> {

    @Query("""
        SELECT p FROM Product p
        WHERE p.active IS NULL OR p.active = true
        """)
    List<Product> findActiveProducts();

    List<Product> findByActiveTrue();

    List<Product> findByActiveFalse();

    List<Product> findByCategoryAndActiveTrue(
            String category);

    Optional<Product> findByNameAndCategory(
            String name,
            String category);

    Optional<Product> findByNameIgnoreCase(
            String name);

    boolean existsByNameIgnoreCase(
            String name);

    boolean existsByNameIgnoreCaseAndCategoryIgnoreCaseAndPackSizeIgnoreCase(
            String name,
            String category,
            String packSize);

    @Query(value = """
        SELECT EXISTS (
            SELECT 1
            FROM products p
            WHERE lower(btrim(p.name, ' ' || chr(9) || chr(10) || chr(13) || chr(12) || chr(11))) = lower(btrim(:name, ' ' || chr(9) || chr(10) || chr(13) || chr(12) || chr(11)))
              AND lower(btrim(p.category, ' ' || chr(9) || chr(10) || chr(13) || chr(12) || chr(11))) = lower(btrim(:category, ' ' || chr(9) || chr(10) || chr(13) || chr(12) || chr(11)))
              AND lower(btrim(coalesce(p.pack_size, ''), ' ' || chr(9) || chr(10) || chr(13) || chr(12) || chr(11)))
                  = lower(btrim(coalesce(:packSize, ''), ' ' || chr(9) || chr(10) || chr(13) || chr(12) || chr(11)))
        )
        """, nativeQuery = true)
    boolean existsByNormalizedIdentity(
            @Param("name") String name,
            @Param("category") String category,
            @Param("packSize") String packSize);

    @Query(value = """
        SELECT EXISTS (
            SELECT 1
            FROM products p
            WHERE p.id <> :productId
              AND lower(btrim(p.name, ' ' || chr(9) || chr(10) || chr(13) || chr(12) || chr(11))) = lower(btrim(:name, ' ' || chr(9) || chr(10) || chr(13) || chr(12) || chr(11)))
              AND lower(btrim(p.category, ' ' || chr(9) || chr(10) || chr(13) || chr(12) || chr(11))) = lower(btrim(:category, ' ' || chr(9) || chr(10) || chr(13) || chr(12) || chr(11)))
              AND lower(btrim(coalesce(p.pack_size, ''), ' ' || chr(9) || chr(10) || chr(13) || chr(12) || chr(11)))
                  = lower(btrim(coalesce(:packSize, ''), ' ' || chr(9) || chr(10) || chr(13) || chr(12) || chr(11)))
        )
        """, nativeQuery = true)
    boolean existsByNormalizedIdentityExcludingId(
            @Param("name") String name,
            @Param("category") String category,
            @Param("packSize") String packSize,
            @Param("productId") Long productId);


    @Modifying(clearAutomatically = true)
    @Query("""
        UPDATE Product p
        SET p.name = :name,
            p.category = :category,
            p.packSize = :packSize,
            p.price = :price,
            p.stockQuantity = COALESCE(
                :stockQuantity, p.stockQuantity),
            p.active = COALESCE(:active, p.active),
            p.description = CASE WHEN :descriptionProvided = true THEN :description ELSE p.description END,
            p.image = CASE WHEN :imageProvided = true THEN :image ELSE p.image END,
            p.fat = CASE WHEN :fatProvided = true THEN :fat ELSE p.fat END,
            p.snf = CASE WHEN :snfProvided = true THEN :snf ELSE p.snf END,
            p.shelfLife = CASE WHEN :shelfLifeProvided = true THEN :shelfLife ELSE p.shelfLife END,
            p.storage = CASE WHEN :storageProvided = true THEN :storage ELSE p.storage END,
            p.variants = CASE WHEN :variantsProvided = true THEN :variants ELSE p.variants END
        WHERE p.id = :productId
        """)
    int updateProductDetails(
            @Param("productId") Long productId,
            @Param("name") String name,
            @Param("category") String category,
            @Param("packSize") String packSize,
            @Param("price") Double price,
            @Param("stockQuantity") Integer stockQuantity,
            @Param("active") Boolean active,
            @Param("description") String description,
            @Param("image") String image,
            @Param("fat") String fat,
            @Param("snf") String snf,
            @Param("shelfLife") String shelfLife,
            @Param("storage") String storage,
            @Param("variants") String variants,
            @Param("descriptionProvided") boolean descriptionProvided,
            @Param("imageProvided") boolean imageProvided,
            @Param("fatProvided") boolean fatProvided,
            @Param("snfProvided") boolean snfProvided,
            @Param("shelfLifeProvided") boolean shelfLifeProvided,
            @Param("storageProvided") boolean storageProvided,
            @Param("variantsProvided") boolean variantsProvided);

    @Modifying(clearAutomatically = true)
    @Query("""
        UPDATE Product p
        SET p.active = false
        WHERE p.id = :productId
        """)
    int deactivateProduct(
            @Param("productId") Long productId);


    @Modifying
    @Query(value = """
        INSERT INTO public.products (
            name,
            category,
            pack_size,
            price,
            image,
            fat,
            snf,
            shelf_life,
            storage,
            description,
            stock_quantity,
            variants,
            active
        )
        VALUES (
            :name,
            :category,
            :packSize,
            :price,
            :image,
            :fat,
            :snf,
            :shelfLife,
            :storage,
            :description,
            :stockQuantity,
            :variants,
            :active
        )
        ON CONFLICT (
            lower(btrim(name,
                ' ' || chr(9) || chr(10) ||
                chr(13) || chr(12) || chr(11))),
            lower(btrim(category,
                ' ' || chr(9) || chr(10) ||
                chr(13) || chr(12) || chr(11))),
            lower(btrim(coalesce(pack_size, ''),
                ' ' || chr(9) || chr(10) ||
                chr(13) || chr(12) || chr(11)))
        )
        DO NOTHING
        """, nativeQuery = true)
    int insertSeedProductIfAbsent(
            @Param("name") String name,
            @Param("category") String category,
            @Param("packSize") String packSize,
            @Param("price") Double price,
            @Param("image") String image,
            @Param("fat") String fat,
            @Param("snf") String snf,
            @Param("shelfLife") String shelfLife,
            @Param("storage") String storage,
            @Param("description") String description,
            @Param("stockQuantity") Integer stockQuantity,
            @Param("variants") String variants,
            @Param("active") Boolean active);

}
