package com.javatechie.service;

import com.javatechie.dto.RefundDecision;
import com.javatechie.model.OrderEntity;
import com.javatechie.model.RefundPolicy;
import com.javatechie.repository.OrderRepository;
import com.javatechie.repository.RefundPolicyRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

@Service
public class RefundService {
    private final RefundPolicyRepository policies;
    private final OrderRepository orders;
    private final RefundApprovalTickets tickets;

    RefundService(RefundPolicyRepository policies, OrderRepository orders, RefundApprovalTickets tickets) {
        this.policies = policies;
        this.orders = orders;
        this.tickets = tickets;
    }

    @Transactional(readOnly = true)
    public RefundDecision checkEligibility(String orderId) {
        if (orderId == null || !orderId.matches("(?i)ORD-[0-9]{1,24}")) {
            return new RefundDecision(false, "A valid order ID is required.");
        }
        return orders.findByOrderId(orderId.toUpperCase(Locale.ROOT))
                .map(this::eligibility)
                .orElseGet(() -> new RefundDecision(false, "Order not found."));
    }

    @Transactional(readOnly = true)
    public RefundPreview preview(String orderId) {
        OrderEntity order = orders.findByOrderId(normalize(orderId)).orElseThrow(RefundService::notFound);
        RefundDecision decision = eligibility(order);
        return new RefundPreview(order.getOrderId(), order.getStatus(), order.getPaymentStatus(),
                order.getTotalAmount(), decision, decision.eligible() ? tickets.issue(order) : null);
    }

    @Transactional
    public RefundResult approve(String orderId, String ticket) {
        OrderEntity order = orders.findByOrderIdForUpdate(normalize(orderId)).orElseThrow(RefundService::notFound);
        if ("REFUNDED".equalsIgnoreCase(order.getPaymentStatus())) {
            return new RefundResult(order.getOrderId(), "ALREADY_REFUNDED");
        }
        RefundDecision decision = eligibility(order);
        if (!decision.eligible()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The order is no longer eligible for a refund.");
        }
        if (!tickets.matches(order, ticket)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Invalid, expired or stale preview. Review the order again.");
        }
        order.setPaymentStatus("REFUNDED");
        order.setStatus("CANCELLED");
        order.setExpectedDelivery(null);
        // The locked JPA entity is written at commit. No payment gateway is connected.
        return new RefundResult(order.getOrderId(), "REFUND_RECORDED");
    }

    private RefundDecision eligibility(OrderEntity order) {
        if (!"PAID".equalsIgnoreCase(order.getPaymentStatus())) {
            return new RefundDecision(false, "Only paid orders can be refunded.");
        }
        if (order.getStatus() == null || order.getStatus().isBlank()
                || order.getTotalAmount() == null || order.getTotalAmount().signum() <= 0) {
            return new RefundDecision(false, "Order details are incomplete.");
        }
        List<RefundPolicy> matches = policies.findTop2ByOrderStatusIgnoreCase(order.getStatus());
        if (matches.size() != 1) {
            return new RefundDecision(false, "A single refund policy could not be found for this status.");
        }
        RefundPolicy policy = matches.getFirst();
        return new RefundDecision(policy.isEligible(),
                policy.getMessage() == null ? "See the configured refund policy." : policy.getMessage());
    }

    private static String normalize(String orderId) {
        if (!orderId.matches("(?i)ORD-[0-9]{1,24}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid order ID.");
        }
        return orderId.toUpperCase(Locale.ROOT);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found.");
    }

    public record RefundPreview(String orderId, String status, String paymentStatus, BigDecimal amount,
                                RefundDecision decision, String ticket) {}

    public record RefundResult(String orderId, String outcome) {}
}
