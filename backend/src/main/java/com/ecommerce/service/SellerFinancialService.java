package com.ecommerce.service;

import com.ecommerce.dto.CreateSellerPayoutRequest;
import com.ecommerce.dto.AdminFinanceSummaryResponse;
import com.ecommerce.dto.PaymentReviewResolutionResponse;
import com.ecommerce.dto.RecordSellerPayoutPaymentRequest;
import com.ecommerce.dto.RejectSellerPayoutRequest;
import com.ecommerce.dto.SellerFinanceSummaryResponse;
import com.ecommerce.dto.SellerLedgerEntryResponse;
import com.ecommerce.dto.SellerPayoutResponse;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.SellerFinancialBalance;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.entity.PaymentReviewResolution;
import com.ecommerce.entity.PaymentMethod;
import com.ecommerce.entity.Payment;
import com.ecommerce.entity.PaymentStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.Seller;
import com.ecommerce.entity.SellerEarningsEntryType;
import com.ecommerce.entity.SellerEarningsLedgerEntry;
import com.ecommerce.entity.SellerOrder;
import com.ecommerce.entity.SellerPayout;
import com.ecommerce.entity.SellerPayoutStatus;
import com.ecommerce.entity.User;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.CodCollectionRepository;
import com.ecommerce.repository.PaymentRepository;
import com.ecommerce.repository.PaymentReviewResolutionRepository;
import com.ecommerce.repository.SellerEarningsLedgerRepository;
import com.ecommerce.repository.SellerOrderRepository;
import com.ecommerce.repository.SellerPayoutRepository;
import com.ecommerce.repository.SellerRepository;
import com.ecommerce.repository.UserRepository;
import jakarta.transaction.Transactional;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import org.springframework.stereotype.Service;

/** Financial ledger and payout state foundation. All amounts are signed INR values with scale 2. */
@Service
public class SellerFinancialService {
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private final SellerRepository sellerRepository;
    private final SellerOrderRepository sellerOrderRepository;
    private final SellerEarningsLedgerRepository ledgerRepository;
    private final SellerPayoutRepository payoutRepository;
    private final CodCollectionRepository codCollectionRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final PaymentReviewResolutionRepository reviewResolutionRepository;

    public SellerFinancialService(SellerRepository sellerRepository, SellerOrderRepository sellerOrderRepository,
            SellerEarningsLedgerRepository ledgerRepository, SellerPayoutRepository payoutRepository,
            CodCollectionRepository codCollectionRepository, PaymentRepository paymentRepository,
            UserRepository userRepository, PaymentReviewResolutionRepository reviewResolutionRepository) {
        this.sellerRepository = sellerRepository; this.sellerOrderRepository = sellerOrderRepository;
        this.ledgerRepository = ledgerRepository; this.payoutRepository = payoutRepository;
        this.codCollectionRepository = codCollectionRepository; this.paymentRepository = paymentRepository;
        this.userRepository = userRepository; this.reviewResolutionRepository = reviewResolutionRepository;
    }

    /** Posts only per-shipment net snapshot after the payment, delivery and review gates pass. */
    @Transactional
    public boolean postEligibleEarning(Long sellerOrderId, Long actorUserId) {
        SellerOrder shipment = sellerOrderRepository.findById(sellerOrderId)
                .orElseThrow(() -> new ResourceNotFoundException("Seller order not found."));
        sellerRepository.findByIdForFinancialUpdate(shipment.getSeller().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Seller not found."));
        if (!isEligible(shipment)) return false;
        String key = "seller-order:" + shipment.getId() + ":earning:v1";
        if (ledgerRepository.findByIdempotencyKey(key).isPresent()) {
            return restoreAfterResolvedReview(shipment, actorUserId);
        }
        User actor = actorUserId == null ? null : userRepository.findById(actorUserId).orElse(null);
        BigDecimal amount = money(shipment.getNetSellerAmount());
        if (amount.signum() <= 0) return false;
        ledgerRepository.save(new SellerEarningsLedgerEntry(shipment.getSeller(), shipment, null,
                SellerEarningsEntryType.EARNING_CREDIT, amount, "SELLER_ORDER_DELIVERED", key,
                "Seller net amount from the immutable checkout commission snapshot", actor));
        return true;
    }

    @Transactional
    public SellerPayout createPayout(Long sellerId, CreateSellerPayoutRequest request, Long adminUserId) {
        User admin = requireAdmin(adminUserId);
        Seller seller = sellerRepository.findByIdForFinancialUpdate(sellerId)
                .orElseThrow(() -> new ResourceNotFoundException("Seller not found."));
        BigDecimal amount = positiveMoney(request.amount());
        SellerPayout existing = payoutRepository.findByRequestReference(request.requestReference().trim()).orElse(null);
        if (existing != null) {
            if (!existing.getSeller().getId().equals(sellerId) || existing.getRequestedAmount().compareTo(amount) != 0)
                throw new IllegalArgumentException("Request reference was already used for a different payout.");
            return existing;
        }
        return payoutRepository.save(new SellerPayout(seller, amount, request.requestReference().trim(), admin, Instant.now()));
    }

    @Transactional
    public SellerFinanceSummaryResponse getSellerFinanceSummary(Long userId) {
        Seller seller = sellerForUser(userId);
        SellerFinancialBalance balance = getBalance(seller.getId());
        return new SellerFinanceSummaryResponse(
                money(ledgerRepository.sumCollectedEarnings(seller.getId())), balance.pendingEarnings(),
                balance.heldEarnings(), balance.availableEarnings(), balance.reservedEarnings(),
                balance.paidEarnings(), money(seller.getCommissionRate()), "INR");
    }

    @Transactional
    public PagedResponse<SellerLedgerEntryResponse> getSellerLedger(Long userId, int page, int size) {
        Long sellerId = sellerForUser(userId).getId();
        Page<SellerEarningsLedgerEntry> entries = ledgerRepository.findBySellerId(sellerId,
                pageRequest(page, size, "createdAt"));
        return PagedResponse.from(entries.map(this::toLedgerResponse));
    }

    @Transactional
    public SellerLedgerEntryResponse getSellerLedgerEntry(Long userId, Long entryId) {
        Long sellerId = sellerForUser(userId).getId();
        return ledgerRepository.findByIdAndSellerId(entryId, sellerId).map(this::toLedgerResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Ledger entry not found."));
    }

    @Transactional
    public PagedResponse<SellerPayoutResponse> getSellerPayouts(Long userId, int page, int size) {
        Long sellerId = sellerForUser(userId).getId();
        return PagedResponse.from(payoutRepository.findBySellerId(sellerId,
                pageRequest(page, size, "createdAt")).map(this::toPayoutResponse));
    }

    @Transactional
    public SellerPayoutResponse getSellerPayout(Long userId, Long payoutId) {
        Long sellerId = sellerForUser(userId).getId();
        return payoutRepository.findByIdAndSellerId(payoutId, sellerId).map(this::toPayoutResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Payout not found."));
    }

    @Transactional
    public PagedResponse<SellerPayoutResponse> getAdminPayouts(Long sellerId, SellerPayoutStatus status,
            LocalDate from, LocalDate to, int page, int size) {
        Specification<SellerPayout> filter = (root, query, cb) -> cb.conjunction();
        if (sellerId != null) filter = filter.and((root, query, cb) -> cb.equal(root.get("seller").get("id"), sellerId));
        if (status != null) filter = filter.and((root, query, cb) -> cb.equal(root.get("status"), status));
        if (from != null) filter = filter.and((root, query, cb) -> cb.greaterThanOrEqualTo(
                root.get("createdAt"), from.atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant()));
        if (to != null) filter = filter.and((root, query, cb) -> cb.lessThan(
                root.get("createdAt"), to.plusDays(1).atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant()));
        return PagedResponse.from(payoutRepository.findAll(filter, pageRequest(page, size, "createdAt"))
                .map(this::toPayoutResponse));
    }

    @Transactional
    public SellerPayoutResponse createPayout(CreateSellerPayoutRequest request, Long adminUserId) {
        return toPayoutResponse(createPayout(request.sellerId(), request, adminUserId));
    }

    @Transactional
    public SellerPayoutResponse approvePayoutResponse(Long payoutId, Long adminUserId) {
        return toPayoutResponse(approvePayout(payoutId, adminUserId));
    }

    @Transactional
    public SellerPayoutResponse rejectPayout(Long payoutId, RejectSellerPayoutRequest request, Long adminUserId) {
        return toPayoutResponse(rejectPayout(payoutId, request.reason(), adminUserId));
    }

    @Transactional
    public SellerPayoutResponse recordPayment(Long payoutId, RecordSellerPayoutPaymentRequest request, Long adminUserId) {
        Instant paidAt = request.paymentDate().atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant();
        return toPayoutResponse(recordManualPayment(payoutId, request.transactionReference(), paidAt, adminUserId));
    }

    @Transactional
    public SellerPayoutResponse getAdminPayout(Long payoutId) {
        return payoutRepository.findById(payoutId).map(this::toPayoutResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Payout not found."));
    }

    @Transactional
    public AdminFinanceSummaryResponse getAdminFinanceSummary(Long adminUserId) {
        requireAdmin(adminUserId);
        for (Seller seller : sellerRepository.findAll()) {
            sellerRepository.findByIdForFinancialUpdate(seller.getId())
                    .ifPresent(locked -> synchronizeSellerEarnings(locked.getId()));
        }
        return new AdminFinanceSummaryResponse(
                money(ledgerRepository.sumAllSignedBalances()),
                money(ledgerRepository.sumAllReservedLedgerAmount().negate()),
                money(ledgerRepository.sumAllPayoutPayments().negate()),
                payoutRepository.countByStatus(SellerPayoutStatus.CREATED),
                payoutRepository.countByStatus(SellerPayoutStatus.APPROVED),
                payoutRepository.countByStatus(SellerPayoutStatus.REJECTED),
                payoutRepository.countByStatus(SellerPayoutStatus.PAID),
                paymentRepository.countByManualReviewRequiredTrue(), "INR");
    }

    @Transactional
    public PaymentReviewResolutionResponse resolvePaymentReview(Long paymentId, String note, Long adminUserId) {
        User admin = requireAdmin(adminUserId);
        Payment payment = paymentRepository.findByIdForFinancialUpdate(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found."));
        if (!Boolean.TRUE.equals(payment.getManualReviewRequired()))
            throw new IllegalStateException("Payment has no unresolved manual review.");
        PaymentReviewResolution resolution = reviewResolutionRepository.saveAndFlush(new PaymentReviewResolution(
                payment, payment.getManualReviewCycle(), admin, note.trim()));
        payment.resolveManualReview();
        paymentRepository.save(payment);
        return new PaymentReviewResolutionResponse(paymentId, resolution.getReviewCycle(),
                resolution.getResolutionNote(), admin.getFullName(), resolution.getResolvedAt());
    }

    private Seller sellerForUser(Long userId) {
        return sellerRepository.findWithUserByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Seller account not found."));
    }

    private SellerLedgerEntryResponse toLedgerResponse(SellerEarningsLedgerEntry entry) {
        SellerOrder sellerOrder = entry.getSellerOrder();
        return new SellerLedgerEntryResponse(entry.getId(), entry.getEntryType(), entry.getAmount(),
                entry.getCurrency(), entry.getSourceEvent(), entry.getDescription(),
                sellerOrder != null ? sellerOrder.getSubOrderNumber() : null,
                sellerOrder != null ? sellerOrder.getCommissionRate() : null,
                sellerOrder != null ? sellerOrder.getCommissionAmount() : null,
                entry.getPayout() != null ? entry.getPayout().getRequestReference() : null,
                entry.getActor() != null ? entry.getActor().getFullName() : "System", entry.getCreatedAt());
    }

    private SellerPayoutResponse toPayoutResponse(SellerPayout payout) {
        return new SellerPayoutResponse(payout.getId(), payout.getSeller().getId(), payout.getSeller().getShopName(),
                payout.getRequestedAmount(), payout.getCurrency(), payout.getStatus(), payout.getRequestReference(),
                payout.getCreatedAt(), payout.getCreatedBy().getFullName(), payout.getReviewedAt(),
                payout.getReviewedBy() != null ? payout.getReviewedBy().getFullName() : null,
                payout.getRejectionReason(), payout.getPaidAt(), payout.getBankTransferReference(),
                payout.getPaymentRecordedBy() != null ? payout.getPaymentRecordedBy().getFullName() : null);
    }

    private static PageRequest pageRequest(int page, int size, String sortProperty) {
        if (page < 0) throw new IllegalArgumentException("Page must be zero or greater.");
        int boundedSize = Math.max(1, Math.min(size, 100));
        return PageRequest.of(page, boundedSize, Sort.by(Sort.Direction.DESC, sortProperty));
    }

    /** The seller row lock serializes approvals and ledger mutations for that seller. */
    @Transactional
    public SellerPayout approvePayout(Long payoutId, Long adminUserId) {
        User admin = requireAdmin(adminUserId);
        SellerPayout payout = payoutRepository.findByIdForUpdate(payoutId)
                .orElseThrow(() -> new ResourceNotFoundException("Payout not found."));
        Seller seller = sellerRepository.findByIdForFinancialUpdate(payout.getSeller().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Seller not found."));
        if (payout.getStatus() != SellerPayoutStatus.CREATED) throw new IllegalStateException("Payout is not awaiting approval.");
        synchronizeSellerEarnings(seller.getId());
        BigDecimal available = calculateAvailable(seller.getId());
        if (payout.getRequestedAmount().compareTo(available) > 0)
            throw new IllegalArgumentException("Payout exceeds available seller balance.");
        payout.approve(admin, Instant.now());
        payoutRepository.save(payout);
        append(seller, payout, SellerEarningsEntryType.PAYOUT_RESERVED,
                payout.getRequestedAmount().negate(), "PAYOUT_APPROVED", "payout:" + payoutId + ":reserve", admin);
        return payout;
    }

    @Transactional
    public SellerPayout rejectPayout(Long payoutId, String reason, Long adminUserId) {
        User admin = requireAdmin(adminUserId);
        SellerPayout payout = payoutRepository.findByIdForUpdate(payoutId)
                .orElseThrow(() -> new ResourceNotFoundException("Payout not found."));
        sellerRepository.findByIdForFinancialUpdate(payout.getSeller().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Seller not found."));
        payout.reject(admin, reason, Instant.now());
        return payoutRepository.save(payout);
    }

    @Transactional
    public SellerPayout recordManualPayment(Long payoutId, String bankTransferReference, Instant paymentDate,
            Long adminUserId) {
        User admin = requireAdmin(adminUserId);
        SellerPayout payout = payoutRepository.findByIdForUpdate(payoutId)
                .orElseThrow(() -> new ResourceNotFoundException("Payout not found."));
        Seller seller = sellerRepository.findByIdForFinancialUpdate(payout.getSeller().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Seller not found."));
        if (payout.getStatus() != SellerPayoutStatus.APPROVED) throw new IllegalStateException("Only approved payouts can be paid.");
        synchronizeSellerEarnings(seller.getId());
        if (calculateAvailable(seller.getId()).signum() < 0)
            throw new IllegalStateException("The available seller balance no longer covers approved payout reservations.");
        payout.markPaid(admin, bankTransferReference, paymentDate == null ? Instant.now() : paymentDate);
        payoutRepository.save(payout);
        append(seller, payout, SellerEarningsEntryType.REVERSAL, payout.getRequestedAmount(),
                "PAYOUT_RESERVATION_RELEASED", "payout:" + payoutId + ":release", admin);
        append(seller, payout, SellerEarningsEntryType.PAYOUT_PAID, payout.getRequestedAmount().negate(),
                "MANUAL_BANK_TRANSFER_RECORDED", "payout:" + payoutId + ":paid", admin);
        return payout;
    }

    @Transactional
    public SellerFinancialBalance getBalance(Long sellerId) {
        sellerRepository.findByIdForFinancialUpdate(sellerId)
                .orElseThrow(() -> new ResourceNotFoundException("Seller not found."));
        synchronizeSellerEarnings(sellerId);
        BigDecimal pending = ZERO, held = ZERO, reserved = ZERO, paid = ZERO;
        java.util.Map<Long, BigDecimal> orderEarnings = new java.util.HashMap<>();
        for (SellerEarningsLedgerEntry entry : ledgerRepository.findBySellerIdOrderByCreatedAtAscIdAsc(sellerId)) {
            if (entry.getSellerOrder() != null && (entry.getEntryType() == SellerEarningsEntryType.EARNING_CREDIT
                    || entry.getEntryType() == SellerEarningsEntryType.REVERSAL)) {
                orderEarnings.merge(entry.getSellerOrder().getId(), entry.getAmount(), BigDecimal::add);
            }
            if (entry.getEntryType() == SellerEarningsEntryType.PAYOUT_RESERVED) reserved = reserved.add(entry.getAmount().negate());
            if (entry.getEntryType() == SellerEarningsEntryType.PAYOUT_PAID) paid = paid.add(entry.getAmount().negate());
            if (entry.getEntryType() == SellerEarningsEntryType.REVERSAL && entry.getPayout() != null)
                reserved = reserved.subtract(entry.getAmount());
        }
        for (SellerOrder shipment : sellerOrderRepository.findBySellerIdOrderByIdAsc(sellerId)) {
            if (shipment.getStatus() == OrderStatus.CANCELLED) continue;
            if (isHeld(shipment) && meetsPaymentAndDeliveryRequirements(shipment)) {
                held = held.add(money(shipment.getNetSellerAmount()));
                continue;
            }
            if (orderEarnings.getOrDefault(shipment.getId(), ZERO).signum() > 0) continue;
            if (!isEligible(shipment)) pending = pending.add(money(shipment.getNetSellerAmount()));
        }
        BigDecimal available = ledgerRepository.sumSignedBalance(sellerId);
        if (available == null) available = ZERO;
        return new SellerFinancialBalance(scale(pending), scale(held), scale(available), scale(reserved), scale(paid), "INR");
    }

    private void synchronizeSellerEarnings(Long sellerId) {
        for (SellerOrder shipment : sellerOrderRepository.findBySellerIdOrderByIdAsc(sellerId)) {
            synchronizeShipmentEarning(shipment);
        }
    }

    @Transactional
    public SellerFinancialBalance getBalanceForSellerUser(Long userId) {
        Seller seller = sellerRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Seller account not found."));
        return getBalance(seller.getId());
    }

    @Transactional
    public SellerEarningsLedgerEntry recordAdjustment(Long sellerId, BigDecimal signedAmount,
            String reference, String description, Long adminUserId) {
        User admin = requireAdmin(adminUserId);
        Seller seller = sellerRepository.findByIdForFinancialUpdate(sellerId)
                .orElseThrow(() -> new ResourceNotFoundException("Seller not found."));
        BigDecimal amount = scale(signedAmount);
        if (amount.signum() == 0 || amount.precision() > 12)
            throw new IllegalArgumentException("Adjustment must be a non-zero INR amount within NUMERIC(12,2).");
        if (reference == null || reference.isBlank() || reference.length() > 140)
            throw new IllegalArgumentException("A unique adjustment reference of at most 140 characters is required.");
        String key = "adjustment:" + reference.trim();
        SellerEarningsLedgerEntry existing = ledgerRepository.findByIdempotencyKey(key).orElse(null);
        if (existing != null) {
            if (!existing.getSeller().getId().equals(sellerId) || existing.getAmount().compareTo(amount) != 0)
                throw new IllegalArgumentException("Adjustment reference was already used for a different entry.");
            return existing;
        }
        return ledgerRepository.save(
                new SellerEarningsLedgerEntry(seller, null, null, SellerEarningsEntryType.ADJUSTMENT,
                        amount, "ADMIN_ADJUSTMENT", key, description, admin));
    }

    @Transactional
    public SellerEarningsLedgerEntry recordRefundAdjustment(com.ecommerce.entity.Refund refund, Long adminUserId) {
        User admin=requireAdmin(adminUserId);
        com.ecommerce.entity.ReturnRequest request=refund.getReturnRequest();
        SellerOrder shipment=request.getSellerOrder();
        Seller seller=sellerRepository.findByIdForFinancialUpdate(shipment.getSeller().getId())
                .orElseThrow(()->new ResourceNotFoundException("Seller not found."));
        BigDecimal gross=shipment.getSubtotalAmount();
        if(refund.getAmount().signum()<=0 || refund.getAmount().compareTo(gross)>0)
            throw new IllegalArgumentException("Refund exceeds this seller shipment's refundable gross amount.");
        BigDecimal sellerShare=refund.getAmount().multiply(shipment.getNetSellerAmount())
                .divide(gross,2,RoundingMode.HALF_UP).negate();
        String key="refund:"+refund.getId()+":seller-ledger-adjustment";
        return ledgerRepository.findByIdempotencyKey(key).orElseGet(()->ledgerRepository.save(
                new SellerEarningsLedgerEntry(seller,shipment,null,SellerEarningsEntryType.ADJUSTMENT,
                        sellerShare,"CUSTOMER_REFUND_CONFIRMED",key,
                        "Seller share adjusted after confirmed refund; any deficit remains an outstanding seller balance",admin,refund)));
    }

    private boolean isEligible(SellerOrder shipment) {
        return meetsPaymentAndDeliveryRequirements(shipment) && !isHeld(shipment);
    }

    private boolean meetsPaymentAndDeliveryRequirements(SellerOrder shipment) {
        if (shipment.getStatus() != OrderStatus.DELIVERED) return false;
        if (shipment.getParentOrder().getPaymentMethod() == PaymentMethod.RAZORPAY)
            return shipment.getParentOrder().getPaymentStatus() == PaymentStatus.PAID;
        if (shipment.getParentOrder().getPaymentMethod() == PaymentMethod.COD)
            return codCollectionRepository.existsBySellerOrderId(shipment.getId());
        return false;
    }

    private boolean isHeld(SellerOrder shipment) {
        if (shipment.getParentOrder().getPaymentMethod() != PaymentMethod.RAZORPAY) return false;
        return paymentRepository.existsByOrderIdAndManualReviewRequiredTrue(shipment.getParentOrder().getId());
    }

    private void synchronizeShipmentEarning(SellerOrder shipment) {
        String creditKey = "seller-order:" + shipment.getId() + ":earning:v1";
        SellerEarningsLedgerEntry original = ledgerRepository.findByIdempotencyKey(creditKey).orElse(null);
        if (original == null) {
            if (isEligible(shipment)) postEligibleEarning(shipment.getId(), null);
            return;
        }
        boolean blocked = !isEligible(shipment);
        String reversalKey = reversalKey(shipment);
        SellerEarningsLedgerEntry reversal = ledgerRepository.findByIdempotencyKey(reversalKey).orElse(null);
        if (blocked && reversal == null) {
            ledgerRepository.save(new SellerEarningsLedgerEntry(shipment.getSeller(), shipment, null,
                    SellerEarningsEntryType.REVERSAL, original.getAmount().negate(),
                    "EARNING_BECAME_INELIGIBLE", reversalKey,
                    "Prior earning credit reversed after payment, delivery, cancellation, or review eligibility changed", null));
        } else if (!blocked && reversal != null && isEligible(shipment)) {
            String restoreKey = restorationKey(shipment);
            if (ledgerRepository.findByIdempotencyKey(restoreKey).isEmpty()) {
                ledgerRepository.save(new SellerEarningsLedgerEntry(shipment.getSeller(), shipment, null,
                        SellerEarningsEntryType.EARNING_CREDIT, original.getAmount(),
                        "EARNING_RESTORED_AFTER_REVIEW", restoreKey,
                        "Earning restored after the manual review hold was resolved", null));
            }
        }
    }

    private boolean restoreAfterResolvedReview(SellerOrder shipment, Long actorUserId) {
        String reversalKey = reversalKey(shipment);
        SellerEarningsLedgerEntry reversal = ledgerRepository.findByIdempotencyKey(reversalKey).orElse(null);
        if (reversal == null) return false;
        String restoreKey = restorationKey(shipment);
        if (ledgerRepository.findByIdempotencyKey(restoreKey).isPresent()) return false;
        SellerEarningsLedgerEntry original = ledgerRepository.findByIdempotencyKey(
                "seller-order:" + shipment.getId() + ":earning:v1").orElseThrow();
        User actor = actorUserId == null ? null : userRepository.findById(actorUserId).orElse(null);
        ledgerRepository.save(new SellerEarningsLedgerEntry(shipment.getSeller(), shipment, null,
                SellerEarningsEntryType.EARNING_CREDIT, original.getAmount(),
                "EARNING_RESTORED_AFTER_REVIEW", restoreKey,
                "Earning restored after the manual review hold was resolved", actor));
        return true;
    }

    private String reversalKey(SellerOrder shipment) {
        int cycle = paymentRepository.findTopByOrderIdOrderByCreatedAtDesc(shipment.getParentOrder().getId())
                .map(Payment::getManualReviewCycle).orElse(0);
        if (cycle > 0) return "seller-order:" + shipment.getId() + ":eligibility-reversal:review:" + cycle;
        return "seller-order:" + shipment.getId() + ":eligibility-reversal:v1";
    }

    private String restorationKey(SellerOrder shipment) {
        int cycle = paymentRepository.findTopByOrderIdOrderByCreatedAtDesc(shipment.getParentOrder().getId())
                .map(Payment::getManualReviewCycle).orElse(0);
        if (cycle <= 0) cycle = 1;
        return "seller-order:" + shipment.getId() + ":earning-restored:review:" + cycle;
    }

    private void append(Seller seller, SellerPayout payout, SellerEarningsEntryType type, BigDecimal amount,
            String event, String key, User actor) {
        ledgerRepository.save(new SellerEarningsLedgerEntry(seller, null, payout, type, scale(amount), event, key, null, actor));
    }
    private BigDecimal calculateAvailable(Long sellerId) {
        BigDecimal result = ledgerRepository.sumSignedBalance(sellerId);
        return result == null ? ZERO : scale(result);
    }
    private User requireAdmin(Long id) {
        User user = userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Administrator not found."));
        if (user.getRole() != Role.ADMIN || !Boolean.TRUE.equals(user.getActive())) throw new SecurityException("Active administrator access is required.");
        return user;
    }
    private static BigDecimal positiveMoney(BigDecimal value) {
        BigDecimal result = scale(value);
        if (result.signum() <= 0) throw new IllegalArgumentException("Amount must be greater than zero.");
        return result;
    }
    private static BigDecimal money(BigDecimal value) { return value == null ? ZERO : scale(value); }
    private static BigDecimal scale(BigDecimal value) { return value.setScale(2, RoundingMode.HALF_UP); }
}
