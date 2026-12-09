package com.ecommerce.repository;

import com.ecommerce.entity.KycDocumentType;
import com.ecommerce.entity.SellerKycDocument;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for private {@link SellerKycDocument} records.
 */
public interface SellerKycDocumentRepository extends JpaRepository<SellerKycDocument, Long> {

    List<SellerKycDocument> findBySellerIdOrderByDocumentTypeAsc(Long sellerId);

    List<SellerKycDocument> findBySellerIdIn(Collection<Long> sellerIds);

    Optional<SellerKycDocument> findByIdAndSellerId(Long id, Long sellerId);

    Optional<SellerKycDocument> findBySellerIdAndDocumentType(Long sellerId, KycDocumentType documentType);
}
