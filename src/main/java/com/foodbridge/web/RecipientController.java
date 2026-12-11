package com.foodbridge.web;

import com.foodbridge.domain.Allocation;
import com.foodbridge.domain.Recipient;
import com.foodbridge.service.AllocationService;
import com.foodbridge.service.RecipientService;
import com.foodbridge.web.dto.CreateRecipientRequest;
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
@RequestMapping("/api/recipients")
public class RecipientController {

    private final RecipientService recipients;
    private final AllocationService allocations;

    public RecipientController(RecipientService recipients, AllocationService allocations) {
        this.recipients = recipients;
        this.allocations = allocations;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Recipient register(@Valid @RequestBody CreateRecipientRequest r) {
        return recipients.register(r.name(), r.orgType(), r.email(), r.phone(), r.latitude(), r.longitude(),
                r.dailyCapacity(), r.acceptsVegOrDefault(), r.acceptsNonVegOrDefault(), r.hasRefrigerationOrDefault());
    }

    @GetMapping
    public List<Recipient> list() {
        return recipients.list();
    }

    @GetMapping("/{id}")
    public Recipient get(@PathVariable long id) {
        return recipients.get(id);
    }

    /** The recipient's inbox: food allocated to it, newest first. */
    @GetMapping("/{id}/allocations")
    public List<Allocation> allocations(@PathVariable long id,
                                        @RequestParam(defaultValue = "50") @Min(1) @Max(500) int limit) {
        recipients.get(id);
        return allocations.forRecipient(id, limit);
    }

    @PostMapping("/{id}/pause")
    public Recipient pause(@PathVariable long id) {
        return recipients.setActive(id, false);
    }

    @PostMapping("/{id}/resume")
    public Recipient resume(@PathVariable long id) {
        return recipients.setActive(id, true);
    }
}
