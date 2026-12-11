package com.foodbridge.domain;

/** Allocation lifecycle: PENDING -> PICKED_UP -> DELIVERED, or PENDING -> CANCELLED. */
public enum AllocationStatus {
    PENDING, PICKED_UP, DELIVERED, CANCELLED
}
