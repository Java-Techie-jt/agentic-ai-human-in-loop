package com.javatechie.repository;

import com.javatechie.model.RefundPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RefundPolicyRepository
        extends JpaRepository<RefundPolicy, Long> {

    List<RefundPolicy> findTop2ByOrderStatusIgnoreCase(String orderStatus);
}