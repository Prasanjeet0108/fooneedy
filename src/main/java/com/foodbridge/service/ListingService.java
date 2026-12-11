package com.foodbridge.service;

import com.foodbridge.domain.DietType;
import com.foodbridge.domain.FoodListing;
import com.foodbridge.domain.ListingStatus;
import com.foodbridge.repository.DonorRepository;
import com.foodbridge.repository.FoodListingRepository;
import com.foodbridge.storage.PhotoStorage;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ListingService {

    private static final Map<String, String> IMAGE_TYPES = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp");

    private final FoodListingRepository listings;
    private final DonorRepository donors;
    private final PhotoStorage photos;
    private final Clock clock;

    public ListingService(FoodListingRepository listings, DonorRepository donors, PhotoStorage photos, Clock clock) {
        this.listings = listings;
        this.donors = donors;
        this.photos = photos;
        this.clock = clock;
    }

    /**
     * @param preparedAt       when the food was cooked; defaults to now
     * @param shelfLifeMinutes how long it stays safe after preparation (alternative to expiresAt)
     * @param expiresAt        absolute expiry (alternative to shelfLifeMinutes)
     */
    public ListingView create(long donorId, String title, DietType dietType, int meals, boolean requiresRefrigeration,
                              Instant preparedAt, Integer shelfLifeMinutes, Instant expiresAt) {
        donors.findById(donorId).orElseThrow(() -> new NotFoundException("Donor", donorId));
        Instant now = clock.instant();
        Instant prepared = preparedAt != null ? preparedAt : now;
        if (prepared.isAfter(now.plus(Duration.ofMinutes(5)))) {
            throw new InvalidRequestException("preparedAt cannot be in the future");
        }
        if ((shelfLifeMinutes == null) == (expiresAt == null)) {
            throw new InvalidRequestException("Provide exactly one of shelfLifeMinutes or expiresAt");
        }
        Instant expiry = expiresAt != null ? expiresAt : prepared.plus(Duration.ofMinutes(shelfLifeMinutes));
        if (!expiry.isAfter(prepared)) {
            throw new InvalidRequestException("expiresAt must be after preparedAt");
        }
        if (!expiry.isAfter(now)) {
            throw new InvalidRequestException("This food has already expired; it cannot be listed");
        }
        long id = listings.insert(donorId, title.trim(), dietType, meals, requiresRefrigeration, prepared, expiry, now);
        return get(id);
    }

    public ListingView get(long id) {
        return view(listings.findById(id).orElseThrow(() -> new NotFoundException("Listing", id)));
    }

    public List<ListingView> list(ListingStatus status, int limit) {
        return listings.findRecent(status, limit).stream().map(this::view).toList();
    }

    public ListingView cancel(long id) {
        if (listings.cancel(id) == 0) {
            FoodListing listing = listings.findById(id).orElseThrow(() -> new NotFoundException("Listing", id));
            throw new ConflictException("Listing " + id + " is " + listing.status() + " and can no longer be cancelled");
        }
        return get(id);
    }

    /** Reserves an S3 key for the listing's photo and returns a presigned upload URL for it. */
    public PhotoStorage.PresignedUpload createPhotoUpload(long id, String contentType) {
        String extension = IMAGE_TYPES.get(contentType);
        if (extension == null) {
            throw new InvalidRequestException("contentType must be one of " + IMAGE_TYPES.keySet());
        }
        String key = "listings/" + id + "/" + UUID.randomUUID() + "." + extension;
        if (listings.setPhotoKey(id, key) == 0) {
            throw new NotFoundException("Listing", id);
        }
        return photos.createUpload(key, contentType);
    }

    private ListingView view(FoodListing listing) {
        String url = listing.photoKey() == null ? null : photos.viewUrl(listing.photoKey());
        return new ListingView(listing, url);
    }
}
