package com.foodbridge.web;

import com.foodbridge.domain.Allocation;
import com.foodbridge.domain.AllocationStatus;
import com.foodbridge.service.AllocationService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/allocations")
public class AllocationController {

    private final AllocationService allocations;

    public AllocationController(AllocationService allocations) {
        this.allocations = allocations;
    }

    @GetMapping
    public List<Allocation> list(@RequestParam(required = false) AllocationStatus status,
                                 @RequestParam(defaultValue = "50") @Min(1) @Max(500) int limit) {
        return allocations.list(status, limit);
    }

    @GetMapping("/{id}")
    public Allocation get(@PathVariable long id) {
        return allocations.get(id);
    }

    @PostMapping("/{id}/pickup")
    public Allocation pickUp(@PathVariable long id) {
        return allocations.pickUp(id);
    }

    @PostMapping("/{id}/deliver")
    public Allocation deliver(@PathVariable long id) {
        return allocations.deliver(id);
    }

    @PostMapping("/{id}/cancel")
    public Allocation cancel(@PathVariable long id) {
        return allocations.cancel(id);
    }
}
