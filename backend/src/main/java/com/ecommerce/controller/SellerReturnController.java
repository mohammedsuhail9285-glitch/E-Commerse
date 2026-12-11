package com.ecommerce.controller;

import com.ecommerce.dto.*;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.service.ReturnManagementService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/seller/returns") @PreAuthorize("hasRole('SELLER')")
public class SellerReturnController {
    private final ReturnManagementService service;
    public SellerReturnController(ReturnManagementService service){this.service=service;}
    @GetMapping public PagedResponse<ReturnRequestResponse> list(@AuthenticationPrincipal ShopSphereUserDetails u,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return service.sellerReturns(u.getUserId(),page,size);}
    @GetMapping("/{id}") public ReturnRequestResponse detail(@PathVariable Long id,@AuthenticationPrincipal ShopSphereUserDetails u){return service.sellerReturn(id,u.getUserId());}
    @PostMapping("/{id}/response") public ReturnRequestResponse response(@PathVariable Long id,@Valid @RequestBody ReturnNoteRequest request,@AuthenticationPrincipal ShopSphereUserDetails u){return service.sellerResponse(id,request.reason(),u.getUserId());}
}
