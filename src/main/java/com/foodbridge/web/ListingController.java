package com.foodbridge.web;

import com.foodbridge.domain.Allocation;
import com.foodbridge.domain.ListingStatus;
import com.foodbridge.service.AllocationService;
import com.foodbridge.service.ListingService;
import com.foodbridge.service.ListingView;
import com.foodbridge.storage.PhotoStorage;
import com.foodbridge.web.dto.CreateListingRequest;
import com.foodbridge.web.dto.PhotoUploadRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/listings")
public class ListingController {

    private final ListingService listings;
    private final AllocationService allocations;

    public ListingController(ListingService listings, AllocationService allocations) {
        this.listings = listings;
        this.allocations = allocations;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ListingView create(@Valid @RequestBody CreateListingRequest r) {
        return listings.create(r.donorId(), r.title(), r.dietType(), r.quantityMeals(),
                Boolean.TRUE.equals(r.requiresRefrigeration()),
                r.preparedAt() == null ? null : r.preparedAt().toInstant(),
                r.shelfLifeMinutes(),
                r.expiresAt() == null ? null : r.expiresAt().toInstant());
    }

    @GetMapping
    public List<ListingView> list(@RequestParam(required = false) ListingStatus status,
                                  @RequestParam(defaultValue = "50") @Min(1) @Max(500) int limit) {
        return listings.list(status, limit);
    }

    @GetMapping("/{id}")
    public ListingView get(@PathVariable long id) {
        return listings.get(id);
    }

    @GetMapping("/{id}/allocations")
    public List<Allocation> allocations(@PathVariable long id) {
        listings.get(id);
        return allocations.forListing(id);
    }

    @PostMapping("/{id}/cancel")
    public ListingView cancel(@PathVariable long id) {
        return listings.cancel(id);
    }

    /** Step 1 of a photo upload: get a presigned URL, then PUT the image bytes to it. */
    @PostMapping("/{id}/photo")
    public PhotoStorage.PresignedUpload photoUpload(@PathVariable long id, @Valid @RequestBody PhotoUploadRequest r) {
        return listings.createPhotoUpload(id, r.contentType());
    }
}
