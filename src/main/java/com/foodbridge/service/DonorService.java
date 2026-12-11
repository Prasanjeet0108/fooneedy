package com.foodbridge.service;

import com.foodbridge.domain.Donor;
import com.foodbridge.domain.DonorType;
import com.foodbridge.repository.DonorRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DonorService {

    private final DonorRepository donors;

    public DonorService(DonorRepository donors) {
        this.donors = donors;
    }

    public Donor register(String name, DonorType type, String email, String phone, double latitude, double longitude) {
        long id = donors.insert(name.trim(), type, email.trim().toLowerCase(), phone, latitude, longitude);
        return get(id);
    }

    public Donor get(long id) {
        return donors.findById(id).orElseThrow(() -> new NotFoundException("Donor", id));
    }

    public List<Donor> list() {
        return donors.findAll();
    }
}
