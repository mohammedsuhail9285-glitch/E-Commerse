package com.ecommerce.dto;

import com.ecommerce.entity.ReturnReason;
import com.ecommerce.entity.ReturnStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record ReturnRequestResponse(Long id, Long sellerOrderId, String subOrderNumber, String sellerName,
        Long customerId, ReturnReason reason, String description, ReturnStatus status,
        String decisionReason, String inspectionNotes, Instant deliveredAt, Instant createdAt,
        Instant decidedAt, Instant receivedAt, Instant inspectedAt, BigDecimal sellerNetAmount) {}
