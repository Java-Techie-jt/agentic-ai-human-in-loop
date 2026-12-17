package com.javatechie.service;

import com.javatechie.model.ShipmentTracking;

import java.util.List;
import java.util.Optional;
import com.javatechie.repository.ShipmentTrackingRepository;
import org.springframework.stereotype.Service;

@Service
public class ShippingService {

    private final ShipmentTrackingRepository repository;

    public ShippingService(ShipmentTrackingRepository repository) {
        this.repository = repository;
    }

    public Optional<ShipmentTracking> getTracking(String orderId) {
        List<ShipmentTracking> matches = repository.findTop2ByOrderId(orderId);
        return matches.size() == 1 ? Optional.of(matches.getFirst()) : Optional.empty();
    }
}
