package com.foodbridge.web.dto;

import jakarta.validation.constraints.NotBlank;

public record PhotoUploadRequest(@NotBlank String contentType) {
}
