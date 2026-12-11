package com.ecommerce.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
public record ReturnNoteRequest(@NotBlank @Size(max=1000) String reason) {}
