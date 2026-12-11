package com.foodbridge.web;

import com.foodbridge.domain.Donor;
import com.foodbridge.service.DonorService;
import com.foodbridge.web.dto.CreateDonorRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/donors")
public class DonorController {

    private final DonorService donors;

    public DonorController(DonorService donors) {
        this.donors = donors;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Donor register(@Valid @RequestBody CreateDonorRequest request) {
        return donors.register(request.name(), request.donorType(), request.email(), request.phone(),
                request.latitude(), request.longitude());
    }

    @GetMapping
    public List<Donor> list() {
        return donors.list();
    }

    @GetMapping("/{id}")
    public Donor get(@PathVariable long id) {
        return donors.get(id);
    }
}
