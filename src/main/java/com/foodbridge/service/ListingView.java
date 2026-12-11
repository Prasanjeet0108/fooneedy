package com.foodbridge.service;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.foodbridge.domain.FoodListing;

/** A listing as returned by the API: the row plus a short-lived photo URL. */
public record ListingView(@JsonUnwrapped FoodListing listing, String photoUrl) {
}
