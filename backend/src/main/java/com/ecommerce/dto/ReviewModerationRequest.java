package com.ecommerce.dto;

import jakarta.validation.constraints.Size;

public record ReviewModerationRequest(@Size(max = 500) String note) {
}
