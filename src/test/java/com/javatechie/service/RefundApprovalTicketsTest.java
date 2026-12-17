package com.javatechie.service;

import com.javatechie.model.OrderEntity;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class RefundApprovalTicketsTest {
    @Test
    void ticketExpiresAtTenMinutesAndMalformedValuesAreRejected() {
        Instant start = Instant.parse("2026-12-17T12:00:00Z");
        byte[] key = new byte[32];
        var tickets = new RefundApprovalTickets(key, Clock.fixed(start, ZoneOffset.UTC));
        var order = new OrderEntity();
        order.setId(1L);
        order.setOrderId("ORD-1");
        order.setStatus("DELAYED");
        order.setPaymentStatus("PAID");
        order.setTotalAmount(new BigDecimal("500.00"));
        String ticket = tickets.issue(order);
        assertTrue(tickets.matches(order, ticket));
        assertFalse(tickets.matches(order, "invalid"));
        assertFalse(tickets.matches(order, "9999999999999999999." + ticket.split("\\.", 2)[1]));
        var expired = new RefundApprovalTickets(key, Clock.fixed(start.plusSeconds(600), ZoneOffset.UTC));
        assertFalse(expired.matches(order, ticket));
    }
}
