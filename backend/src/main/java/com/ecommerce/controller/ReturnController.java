package com.ecommerce.controller;

import com.ecommerce.dto.*;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.service.ReturnManagementService;
import com.ecommerce.service.RefundProcessingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/returns")
public class ReturnController {
    private final ReturnManagementService service;
    private final RefundProcessingService refunds;
    public ReturnController(ReturnManagementService service,RefundProcessingService refunds){this.service=service;this.refunds=refunds;}
    @PostMapping @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<ReturnRequestResponse> create(@Valid @RequestBody CreateReturnRequest request,@AuthenticationPrincipal ShopSphereUserDetails user){return ResponseEntity.status(HttpStatus.CREATED).body(service.request(user.getUserId(),request));}
    @GetMapping("/eligible-shipments") @PreAuthorize("hasRole('CUSTOMER')")
    public java.util.List<EligibleReturnShipmentResponse> eligible(@AuthenticationPrincipal ShopSphereUserDetails user){return service.eligibleShipments(user.getUserId());}
    @GetMapping @PreAuthorize("hasRole('CUSTOMER')")
    public PagedResponse<ReturnRequestResponse> mine(@AuthenticationPrincipal ShopSphereUserDetails user,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return service.customerReturns(user.getUserId(),page,size);}
    @GetMapping("/{id}") @PreAuthorize("hasRole('CUSTOMER')")
    public ReturnRequestResponse detail(@PathVariable Long id,@AuthenticationPrincipal ShopSphereUserDetails user){return service.customerReturn(id,user.getUserId());}
    @PostMapping("/{id}/cancel") @PreAuthorize("hasRole('CUSTOMER')")
    public ReturnRequestResponse cancel(@PathVariable Long id,@AuthenticationPrincipal ShopSphereUserDetails user){return service.cancel(id,user.getUserId());}
    @GetMapping("/{id}/refund") @PreAuthorize("hasRole('CUSTOMER')")
    public RefundResponse refund(@PathVariable Long id,@AuthenticationPrincipal ShopSphereUserDetails user){return refunds.findForCustomer(id,user.getUserId());}
}
