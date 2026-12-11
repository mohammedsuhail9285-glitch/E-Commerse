package com.ecommerce.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record RecordSellerPayoutPaymentRequest(
        @NotBlank @Size(max = 160) String transactionReference,
        @NotNull LocalDate paymentDate) {}
