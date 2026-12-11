package com.ecommerce.dto;
import java.math.BigDecimal;
import java.time.Instant;
public record EligibleReturnShipmentResponse(Long sellerOrderId,String subOrderNumber,String sellerName,Instant deliveredAt,BigDecimal amount) {}
