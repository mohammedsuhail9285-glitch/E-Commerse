package com.ecommerce.dto;

import java.time.Instant;

public record PaymentReviewResolutionResponse(Long paymentId, Integer reviewCycle,
        String resolutionNote, String resolvedBy, Instant resolvedAt) {}
