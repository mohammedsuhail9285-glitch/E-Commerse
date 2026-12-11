package com.ecommerce.service;

import com.ecommerce.dto.*;
import com.ecommerce.entity.*;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReturnManagementService {
    private static final ZoneId POLICY_ZONE = ZoneId.of("Asia/Kolkata");
    private static final Set<ReturnStatus> ACTIVE = EnumSet.complementOf(EnumSet.of(ReturnStatus.CANCELLED, ReturnStatus.REJECTED, ReturnStatus.CLOSED));
    private final ReturnRequestRepository requests;
    private final ReturnPolicyRepository policies;
    private final ReturnRequestEventRepository events;
    private final SellerOrderRepository sellerOrders;
    private final SellerRepository sellers;
    private final UserRepository users;
    private final CodCollectionRepository codCollections;
    private final ProductRepository products;
    private final int returnWindowDays;
    private final NotificationService notifications;

    public ReturnManagementService(ReturnRequestRepository requests, ReturnPolicyRepository policies,
            ReturnRequestEventRepository events, SellerOrderRepository sellerOrders, SellerRepository sellers,
            UserRepository users, CodCollectionRepository codCollections, ProductRepository products,
            @Value("${app.returns.window-days:7}") int returnWindowDays) {
        this(requests, policies, events, sellerOrders, sellers, users, codCollections, products,
                returnWindowDays, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public ReturnManagementService(ReturnRequestRepository requests, ReturnPolicyRepository policies,
            ReturnRequestEventRepository events, SellerOrderRepository sellerOrders, SellerRepository sellers,
            UserRepository users, CodCollectionRepository codCollections, ProductRepository products,
            @Value("${app.returns.window-days:7}") int returnWindowDays, NotificationService notifications) {
        this.requests=requests; this.policies=policies; this.events=events; this.sellerOrders=sellerOrders;
        this.sellers=sellers; this.users=users; this.codCollections=codCollections; this.products=products;
        this.notifications=notifications;
        if(returnWindowDays!=7) throw new IllegalArgumentException("ShopSphere return window is fixed by policy at seven calendar days.");
        this.returnWindowDays=returnWindowDays;
    }

    @Transactional
    public ReturnRequestResponse request(Long customerId, CreateReturnRequest input) {
        User customer = users.findById(customerId).orElseThrow(() -> new ResourceNotFoundException("Customer not found."));
        SellerOrder shipment = sellerOrders.findByIdForReturnUpdate(input.sellerOrderId())
                .orElseThrow(() -> new ResourceNotFoundException("Seller shipment not found."));
        if (shipment.getParentOrder().getUser()==null || !customerId.equals(shipment.getParentOrder().getUser().getId()))
            throw new org.springframework.security.access.AccessDeniedException("This shipment does not belong to the authenticated customer.");
        if (shipment.getStatus()!=OrderStatus.DELIVERED || shipment.getDeliveredAt()==null)
            throw new IllegalStateException("Only delivered shipments are eligible for return.");
        if (shipment.getParentOrder().getPaymentMethod()==PaymentMethod.RAZORPAY && shipment.getParentOrder().getPaymentStatus()!=PaymentStatus.PAID)
            throw new IllegalStateException("Only confirmed paid shipments may be returned.");
        if (shipment.getParentOrder().getPaymentMethod()==PaymentMethod.COD && !codCollections.existsBySellerOrderId(shipment.getId()))
            throw new IllegalStateException("COD collection must be recorded for this shipment before a return can be requested.");
        LocalDate delivered=shipment.getDeliveredAt().atZone(POLICY_ZONE).toLocalDate();
        LocalDate today=LocalDate.now(POLICY_ZONE);
        if(today.isBefore(delivered) || today.isAfter(delivered.plusDays(returnWindowDays)))
            throw new IllegalStateException("Return requests must be submitted within seven calendar days of delivery.");
        if(shipment.getItems()==null || shipment.getItems().isEmpty()) throw new IllegalStateException("Shipment item details are unavailable.");
        for(OrderItem item:shipment.getItems()) {
            ReturnPolicy policy=effectivePolicy(item.getProduct());
            if(!policy.isEligible() || (input.reason()==ReturnReason.CHANGE_OF_MIND && !policy.isChangeOfMindAllowed()))
                throw new IllegalStateException("One or more products in this shipment are not eligible under the current return policy.");
        }
        if(requests.existsBySellerOrderIdAndStatusIn(shipment.getId(), ACTIVE))
            throw new IllegalStateException("An active return request already exists for this shipment.");
        ReturnRequest saved=requests.save(new ReturnRequest(shipment, customer, input.reason(), input.description().trim()));
        events.save(new ReturnRequestEvent(saved, customer, "REQUESTED", input.reason().name(), Instant.now()));
        notifyReturnChanged(saved, "REQUESTED");
        return response(saved);
    }

    @Transactional(readOnly=true)
    public java.util.List<EligibleReturnShipmentResponse> eligibleShipments(Long customerId) {
        LocalDate today=LocalDate.now(POLICY_ZONE);
        return sellerOrders.findByParentOrderUserIdAndStatus(customerId,OrderStatus.DELIVERED).stream()
                .filter(s->s.getDeliveredAt()!=null
                        && !today.isBefore(s.getDeliveredAt().atZone(POLICY_ZONE).toLocalDate())
                        && !today.isAfter(s.getDeliveredAt().atZone(POLICY_ZONE).toLocalDate().plusDays(returnWindowDays)))
                .filter(s->!requests.existsBySellerOrderIdAndStatusIn(s.getId(),ACTIVE))
                .filter(s->!s.getItems().isEmpty())
                .filter(this::hasConfirmedPaymentOrCodCollection)
                .filter(s->s.getItems().stream().allMatch(i->hasEligiblePolicy(i.getProduct())))
                .map(s->new EligibleReturnShipmentResponse(s.getId(),s.getSubOrderNumber(),s.getSellerNameSnapshot(),s.getDeliveredAt(),s.getSubtotalAmount())).toList();
    }

    @Transactional
    public PagedResponse<ReturnRequestResponse> customerReturns(Long userId,int page,int size) {
        return PagedResponse.from(requests.findByCustomerId(userId,page(page,size)).map(this::response));
    }
    @Transactional
    public PagedResponse<ReturnRequestResponse> sellerReturns(Long userId,int page,int size) {
        Seller seller=sellers.findByUserId(userId).orElseThrow(()->new ResourceNotFoundException("Seller account not found."));
        return PagedResponse.from(requests.findBySellerOrderSellerId(seller.getId(),page(page,size)).map(this::response));
    }
    @Transactional
    public PagedResponse<ReturnRequestResponse> adminReturns(ReturnStatus status,int page,int size) {
        Page<ReturnRequest> result=status==null?requests.findAllByOrderByCreatedAtDesc(page(page,size)):requests.findByStatus(status,page(page,size));
        return PagedResponse.from(result.map(this::response));
    }
    @Transactional
    public ReturnRequestResponse customerReturn(Long id,Long userId) {
        return response(requests.findByIdAndCustomerId(id,userId).orElseThrow(()->new ResourceNotFoundException("Return request not found.")));
    }
    @Transactional
    public ReturnRequestResponse sellerReturn(Long id,Long userId) {
        Seller seller=sellers.findByUserId(userId).orElseThrow(()->new ResourceNotFoundException("Seller account not found."));
        return response(requests.findByIdAndSellerOrderSellerId(id,seller.getId()).orElseThrow(()->new ResourceNotFoundException("Return request not found.")));
    }
    @Transactional
    public ReturnRequestResponse cancel(Long id,Long userId) {
        ReturnRequest request=requests.findByIdForUpdate(id).orElseThrow(()->new ResourceNotFoundException("Return request not found."));
        if(!request.getCustomer().getId().equals(userId)) throw new org.springframework.security.access.AccessDeniedException("Return request ownership required.");
        request.cancel(); events.save(new ReturnRequestEvent(request,request.getCustomer(),"CANCELLED","Customer cancelled request",Instant.now()));
        notifyReturnChanged(request, "CANCELLED");
        return response(request);
    }
    @Transactional
    public ReturnRequestResponse decide(Long id,boolean approve,String reason,Long adminId) {
        User admin=activeAdmin(adminId); ReturnRequest request=locked(id);
        request.decide(admin,approve,reason,Instant.now());
        events.save(new ReturnRequestEvent(request,admin,approve?"APPROVED":"REJECTED",reason.trim(),Instant.now()));
        notifyReturnChanged(request, approve ? "APPROVED" : "REJECTED");
        return response(request);
    }
    @Transactional
    public ReturnRequestResponse receive(Long id,String reason,Long adminId) {
        User admin=activeAdmin(adminId); ReturnRequest request=locked(id); request.receive(Instant.now());
        events.save(new ReturnRequestEvent(request,admin,"RECEIVED",reason.trim(),Instant.now()));
        notifyReturnChanged(request, "RECEIVED"); return response(request);
    }
    @Transactional
    public ReturnRequestResponse inspect(Long id,String notes,Long adminId) {
        User admin=activeAdmin(adminId); ReturnRequest request=locked(id); request.inspect(notes,Instant.now());
        events.save(new ReturnRequestEvent(request,admin,"INSPECTED",notes.trim(),Instant.now()));
        notifyReturnChanged(request, "INSPECTED"); return response(request);
    }
    @Transactional
    public ReturnRequestResponse sellerResponse(Long id,String note,Long sellerUserId) {
        Seller seller=sellers.findByUserId(sellerUserId).orElseThrow(()->new ResourceNotFoundException("Seller account not found."));
        ReturnRequest request=locked(id);
        if(!request.getSellerOrder().getSeller().getId().equals(seller.getId())) throw new org.springframework.security.access.AccessDeniedException("Return request belongs to another seller.");
        if(request.getStatus()!=ReturnStatus.REQUESTED && request.getStatus()!=ReturnStatus.APPROVED) throw new IllegalStateException("Seller response is not allowed in this return state.");
        User actor=users.findById(sellerUserId).orElseThrow(()->new ResourceNotFoundException("Seller user not found."));
        events.save(new ReturnRequestEvent(request,actor,"SELLER_RESPONSE",note.trim(),Instant.now()));
        notifyReturnChanged(request, "SELLER_RESPONSE");
        return response(request);
    }
    @Transactional(readOnly=true)
    public List<ReturnPolicyResponse> policies(){return policies.findAll().stream().map(this::policyResponse).toList();}
    @Transactional
    public ReturnPolicyResponse upsertPolicy(ReturnPolicyRequest input,Long adminId) {
        User admin=activeAdmin(adminId); Product product=null; String category=null; String key;
        if(input.scope()==ReturnPolicyScope.GLOBAL){ if(input.category()!=null||input.productId()!=null) throw new IllegalArgumentException("Global policy cannot include a category or product."); key="GLOBAL"; }
        else if(input.scope()==ReturnPolicyScope.CATEGORY){ if(input.category()==null||input.category().isBlank()||input.productId()!=null) throw new IllegalArgumentException("Category policy requires only a category."); category=input.category().trim(); key="CATEGORY:"+category.toLowerCase(Locale.ROOT); }
        else { if(input.productId()==null||input.category()!=null) throw new IllegalArgumentException("Product policy requires only a product ID."); product=products.findById(input.productId()).orElseThrow(()->new ResourceNotFoundException("Product not found.")); key="PRODUCT:"+product.getId(); }
        ReturnPolicy policy=policies.findByScopeKey(key).orElse(null);
        if(policy==null) policy=policies.save(new ReturnPolicy(input.scope(),category,product,input.eligible(),input.changeOfMindAllowed(),input.conditionRequirements(),admin,Instant.now()));
        else policy.update(input.eligible(),input.changeOfMindAllowed(),input.conditionRequirements(),admin,Instant.now());
        return policyResponse(policy);
    }
    private ReturnPolicy effectivePolicy(Product product) {
        return findEffectivePolicy(product)
                .orElseThrow(()->new IllegalStateException("Return eligibility has not been configured for this product."));
    }
    private Optional<ReturnPolicy> findEffectivePolicy(Product product) {
        return policies.findByScopeKey("PRODUCT:"+product.getId())
                .or(()->policies.findByScopeKey("CATEGORY:"+product.getCategory().toLowerCase(Locale.ROOT)))
                .or(()->policies.findByScopeKey("GLOBAL"));
    }
    private boolean hasEligiblePolicy(Product product) {
        return findEffectivePolicy(product).map(ReturnPolicy::isEligible).orElse(false);
    }
    private boolean hasConfirmedPaymentOrCodCollection(SellerOrder shipment) {
        Order parent = shipment.getParentOrder();
        if (parent.getPaymentMethod() == PaymentMethod.RAZORPAY)
            return parent.getPaymentStatus() == PaymentStatus.PAID;
        return parent.getPaymentMethod() == PaymentMethod.COD
                && codCollections.existsBySellerOrderId(shipment.getId());
    }
    private ReturnPolicyResponse policyResponse(ReturnPolicy p){return new ReturnPolicyResponse(p.getId(),p.getScope(),p.getCategory(),p.getProduct()==null?null:p.getProduct().getId(),p.isEligible(),p.isChangeOfMindAllowed(),p.getConditionRequirements(),p.getUpdatedAt());}
    private ReturnRequest locked(Long id){return requests.findByIdForUpdate(id).orElseThrow(()->new ResourceNotFoundException("Return request not found."));}
    private void notifyReturnChanged(ReturnRequest request,String eventName){if(notifications!=null)notifications.returnChanged(request,eventName);}
    private User activeAdmin(Long id){User u=users.findById(id).orElseThrow(()->new ResourceNotFoundException("Administrator not found."));if(u.getRole()!=Role.ADMIN||!Boolean.TRUE.equals(u.getActive()))throw new SecurityException("Active administrator access is required.");return u;}
    private ReturnRequestResponse response(ReturnRequest r){SellerOrder s=r.getSellerOrder();return new ReturnRequestResponse(r.getId(),s.getId(),s.getSubOrderNumber(),s.getSellerNameSnapshot(),r.getCustomer().getId(),r.getReason(),r.getDescription(),r.getStatus(),r.getAdminDecisionReason(),r.getInspectionNotes(),s.getDeliveredAt(),r.getCreatedAt(),r.getDecidedAt(),r.getReceivedAt(),r.getInspectedAt(),s.getNetSellerAmount());}
    private PageRequest page(int p,int s){if(p<0)throw new IllegalArgumentException("Page must not be negative.");return PageRequest.of(p,Math.max(1,Math.min(100,s)),Sort.by(Sort.Direction.DESC,"createdAt"));}
}
