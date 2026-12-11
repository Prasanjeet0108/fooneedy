package com.foodbridge.domain;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record Allocation(
        long id,
        long listingId,
        String listingTitle,
        long recipientId,
        String recipientName,
        Long matchingRunId,
        int meals,
        BigDecimal distanceKm,
        int etaMinutes,
        AllocationStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime pickedUpAt,
        OffsetDateTime deliveredAt) {
}
