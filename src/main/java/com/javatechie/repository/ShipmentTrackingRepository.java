package com.javatechie.repository;

import com.javatechie.model.ShipmentTracking;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ShipmentTrackingRepository
        extends JpaRepository<ShipmentTracking, Long> {

    List<ShipmentTracking> findTop2ByOrderId(String orderId);
}