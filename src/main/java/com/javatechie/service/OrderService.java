package com.javatechie.service;

import com.javatechie.model.OrderEntity;

import java.util.Optional;
import com.javatechie.repository.OrderRepository;
import org.springframework.stereotype.Service;

@Service
public class OrderService {

    private final OrderRepository orderRepository;

    public OrderService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    public Optional<OrderEntity> getOrderStatus(String orderId) {
        return orderRepository.findByOrderId(orderId);
    }
}
