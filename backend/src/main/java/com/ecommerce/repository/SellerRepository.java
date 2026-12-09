package com.ecommerce.repository;

import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerApprovalStatus;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Spring Data JPA repository for {@link Seller} storefront records.
 */
public interface SellerRepository extends JpaRepository<Seller, Long>, JpaSpecificationExecutor<Seller> {

    Optional<Seller> findFirstByHouseSellerTrueOrderByIdAsc();

    Optional<Seller> findBySlugIgnoreCase(String slug);

    boolean existsBySlugIgnoreCase(String slug);

    Optional<Seller> findByUserId(Long userId);

    @EntityGraph(attributePaths = {"user"})
    Optional<Seller> findWithUserByUserId(Long userId);

    @EntityGraph(attributePaths = {"user"})
    Optional<Seller> findWithUserById(Long id);

    long countByApprovalStatus(SellerApprovalStatus approvalStatus);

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
