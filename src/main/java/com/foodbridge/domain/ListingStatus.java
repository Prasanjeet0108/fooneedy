package com.foodbridge.domain;

public enum ListingStatus {
    AVAILABLE, PARTIALLY_ALLOCATED, ALLOCATED, EXPIRED, CANCELLED;

    /** True while the listing still has meals that the matching engine may hand out. */
    public boolean isOpen() {
        return this == AVAILABLE || this == PARTIALLY_ALLOCATED;
    }
}
