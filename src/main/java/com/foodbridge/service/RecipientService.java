package com.foodbridge.service;

import com.foodbridge.domain.OrgType;
import com.foodbridge.domain.Recipient;
import com.foodbridge.repository.RecipientRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class RecipientService {

    private final RecipientRepository recipients;

    public RecipientService(RecipientRepository recipients) {
        this.recipients = recipients;
    }

    public Recipient register(String name, OrgType type, String email, String phone, double latitude,
                              double longitude, int dailyCapacity, boolean acceptsVeg, boolean acceptsNonVeg,
                              boolean hasRefrigeration) {
        if (!acceptsVeg && !acceptsNonVeg) {
            throw new InvalidRequestException("A recipient must accept veg food, non-veg food, or both");
        }
        long id = recipients.insert(name.trim(), type, email.trim().toLowerCase(), phone, latitude, longitude,
                dailyCapacity, acceptsVeg, acceptsNonVeg, hasRefrigeration);
        return get(id);
    }

    public Recipient get(long id) {
        return recipients.findById(id).orElseThrow(() -> new NotFoundException("Recipient", id));
    }

    public List<Recipient> list() {
        return recipients.findAll();
    }

    /** Pause or resume a recipient (e.g. kitchen closed today). Paused recipients get no food. */
    public Recipient setActive(long id, boolean active) {
        if (recipients.setActive(id, active) == 0) {
            throw new NotFoundException("Recipient", id);
        }
        return get(id);
    }
}
