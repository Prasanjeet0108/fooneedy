package com.foodbridge.matching;

import com.foodbridge.domain.DietType;

/** A recipient and how many more meals it can take today. */
public record RecipientNode(
        long id,
        double latitude,
        double longitude,
        boolean acceptsVeg,
        boolean acceptsNonVeg,
        boolean hasRefrigeration,
        int capacity) {

    public boolean accepts(DietType dietType) {
        return dietType == DietType.VEG ? acceptsVeg : acceptsNonVeg;
    }
}
