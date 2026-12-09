package com.ecommerce.repository;

import com.ecommerce.entity.Seller;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for {@link Seller} storefront records.
 */
public interface SellerRepository extends JpaRepository<Seller, Long> {

    Optional<Seller> findFirstByHouseSellerTrueOrderByIdAsc();

    Optional<Seller> findBySlugIgnoreCase(String slug);

    /**
     * Resolves the default platform house seller ("ShopSphere Direct") created during Phase 0 migration.
     */
    default Seller resolveDefaultHouseSeller() {
        return findFirstByHouseSellerTrueOrderByIdAsc()
                .or(() -> findBySlugIgnoreCase(Seller.HOUSE_SELLER_SLUG))
                .orElseThrow(() -> new IllegalStateException(
                        "Default house seller ('ShopSphere Direct') is missing. Ensure Flyway migrations have executed."
                ));
    }
}
