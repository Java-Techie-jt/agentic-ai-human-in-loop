package com.javatechie.tool;

import com.javatechie.service.OrderService;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.stereotype.Service;

@Service
public class OrderTools {

    private final OrderService orderService;

    public OrderTools(OrderService orderService) {
        this.orderService = orderService;
    }

    @Tool("Get the current status and delivery information for an order")
    public String getOrderStatus(String orderId) {
        return orderService.getOrderStatus(orderId)
                .map(order -> """
                        Order ID: %s
                        Product: %s
                        Status: %s
                        Expected delivery: %s
                        """.formatted(order.getOrderId(), order.getProductName(),
                        order.getStatus(), order.getExpectedDelivery()))
                .orElse("Order not found.");
    }
}
