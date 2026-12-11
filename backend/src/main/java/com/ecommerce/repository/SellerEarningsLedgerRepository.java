package com.ecommerce.repository;

import com.ecommerce.entity.SellerEarningsLedgerEntry;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SellerEarningsLedgerRepository extends JpaRepository<SellerEarningsLedgerEntry, Long> {
    Optional<SellerEarningsLedgerEntry> findByIdempotencyKey(String idempotencyKey);
    List<SellerEarningsLedgerEntry> findBySellerIdOrderByCreatedAtAscIdAsc(Long sellerId);
    Page<SellerEarningsLedgerEntry> findBySellerId(Long sellerId, Pageable pageable);
    Optional<SellerEarningsLedgerEntry> findByIdAndSellerId(Long id, Long sellerId);
    @Query("select coalesce(sum(e.amount), 0) from SellerEarningsLedgerEntry e where e.seller.id = :sellerId")
    BigDecimal sumSignedBalance(@Param("sellerId") Long sellerId);

    @Query("select coalesce(sum(e.amount), 0) from SellerEarningsLedgerEntry e where e.seller.id = :sellerId "
            + "and (e.entryType = com.ecommerce.entity.SellerEarningsEntryType.EARNING_CREDIT "
            + "or (e.entryType = com.ecommerce.entity.SellerEarningsEntryType.REVERSAL and e.sellerOrder is not null) "
            + "or (e.entryType = com.ecommerce.entity.SellerEarningsEntryType.ADJUSTMENT and e.refund is not null))")
    BigDecimal sumCollectedEarnings(@Param("sellerId") Long sellerId);

    @Query("select coalesce(sum(e.amount), 0) from SellerEarningsLedgerEntry e")
    BigDecimal sumAllSignedBalances();

    @Query("select coalesce(sum(e.amount), 0) from SellerEarningsLedgerEntry e "
            + "where e.entryType = com.ecommerce.entity.SellerEarningsEntryType.PAYOUT_RESERVED "
            + "or (e.entryType = com.ecommerce.entity.SellerEarningsEntryType.REVERSAL and e.payout is not null)")
    BigDecimal sumAllReservedLedgerAmount();

    @Query("select coalesce(sum(e.amount), 0) from SellerEarningsLedgerEntry e "
            + "where e.entryType = com.ecommerce.entity.SellerEarningsEntryType.PAYOUT_PAID")
    BigDecimal sumAllPayoutPayments();
}
