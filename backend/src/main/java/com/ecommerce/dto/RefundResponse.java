package com.ecommerce.dto;
import com.ecommerce.entity.RefundMethod;
import com.ecommerce.entity.RefundStatus;
import java.math.BigDecimal;
import java.time.Instant;
public record RefundResponse(Long id,Long returnRequestId,BigDecimal amount,RefundMethod method,RefundStatus status,String providerRefundId,String evidenceReference,String failureReason,Instant initiatedAt,Instant confirmedAt) {}
