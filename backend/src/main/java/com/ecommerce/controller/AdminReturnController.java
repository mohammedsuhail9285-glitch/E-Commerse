package com.ecommerce.controller;

import com.ecommerce.dto.*;
import com.ecommerce.entity.ReturnStatus;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.service.ReturnManagementService;
import com.ecommerce.service.RefundProcessingService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/admin/returns") @PreAuthorize("hasRole('ADMIN')")
public class AdminReturnController {
    private final ReturnManagementService service;
    private final RefundProcessingService refunds;
    public AdminReturnController(ReturnManagementService service,RefundProcessingService refunds){this.service=service;this.refunds=refunds;}
    @GetMapping public PagedResponse<ReturnRequestResponse> list(@RequestParam(required=false) ReturnStatus status,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return service.adminReturns(status,page,size);}
    @GetMapping("/policies") public List<ReturnPolicyResponse> policies(){return service.policies();}
    @PutMapping("/policies") public ReturnPolicyResponse policy(@Valid @RequestBody ReturnPolicyRequest request,@AuthenticationPrincipal ShopSphereUserDetails u){return service.upsertPolicy(request,u.getUserId());}
    @PostMapping("/{id}/approve") public ReturnRequestResponse approve(@PathVariable Long id,@Valid @RequestBody ReturnNoteRequest request,@AuthenticationPrincipal ShopSphereUserDetails u){return service.decide(id,true,request.reason(),u.getUserId());}
    @PostMapping("/{id}/reject") public ReturnRequestResponse reject(@PathVariable Long id,@Valid @RequestBody ReturnNoteRequest request,@AuthenticationPrincipal ShopSphereUserDetails u){return service.decide(id,false,request.reason(),u.getUserId());}
    @PostMapping("/{id}/receive") public ReturnRequestResponse receive(@PathVariable Long id,@Valid @RequestBody ReturnNoteRequest request,@AuthenticationPrincipal ShopSphereUserDetails u){return service.receive(id,request.reason(),u.getUserId());}
    @PostMapping("/{id}/inspect") public ReturnRequestResponse inspect(@PathVariable Long id,@Valid @RequestBody ReturnNoteRequest request,@AuthenticationPrincipal ShopSphereUserDetails u){return service.inspect(id,request.reason(),u.getUserId());}
    @PostMapping("/{id}/refund") public RefundResponse refund(@PathVariable Long id,@Valid @RequestBody InitiateRefundRequest request,@AuthenticationPrincipal ShopSphereUserDetails u){return refunds.initiate(id,request.amount(),u.getUserId());}
    @GetMapping("/{id}/refund") public RefundResponse refundDetails(@PathVariable Long id){return refunds.find(id);}
    @PostMapping("/refunds/{refundId}/reconcile") public RefundResponse reconcile(@PathVariable Long refundId,@AuthenticationPrincipal ShopSphereUserDetails u){return refunds.reconcile(refundId,u.getUserId());}
    @PostMapping("/refunds/{refundId}/confirm-cod") public RefundResponse confirmCod(@PathVariable Long refundId,@Valid @RequestBody ReturnNoteRequest request,@AuthenticationPrincipal ShopSphereUserDetails u){return refunds.confirmCod(refundId,request.reason(),u.getUserId());}
}
