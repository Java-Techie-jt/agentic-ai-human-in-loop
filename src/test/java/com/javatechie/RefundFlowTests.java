package com.javatechie;

import com.javatechie.config.SupportAccessFilter;
import com.javatechie.model.OrderEntity;
import com.javatechie.model.RefundPolicy;
import com.javatechie.model.ShipmentTracking;
import com.javatechie.repository.OrderRepository;
import com.javatechie.repository.RefundPolicyRepository;
import com.javatechie.repository.ShipmentTrackingRepository;
import com.javatechie.service.RefundService;
import com.javatechie.tool.OrderTools;
import com.javatechie.tool.ShippingTools;
import dev.langchain4j.agent.tool.Tool;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class RefundFlowTests {
    private static final String OPERATOR = "Bearer test-operator-token-not-for-production";
    private static final String APPROVER = "Bearer test-approver-token-not-for-production";

    @Autowired RefundService refunds;
    @Autowired OrderRepository orders;
    @Autowired RefundPolicyRepository policies;
    @Autowired ShipmentTrackingRepository shipments;
    @Autowired OrderTools orderTools;
    @Autowired ShippingTools shippingTools;
    @Autowired WebApplicationContext context;
    @Autowired SupportAccessFilter access;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(access).build();
        orders.deleteAll();
        policies.deleteAll();
        shipments.deleteAll();
        saveOrder("ORD-1", "PAID");
        saveOrder("ORD-2", "PAID");
        savePolicy(true);
    }

    @Test
    void reviewIsReadOnlyAndSeparateApproverCanApprove() throws Exception {
        mvc.perform(post("/api/ai-support/refunds/ORD-1/preview").header(HttpHeaders.AUTHORIZATION, OPERATOR))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.decision.eligible").value(true))
                .andExpect(jsonPath("$.ticket").isString());
        assertUnchanged("ORD-1");
        String ticket = refunds.preview("ORD-1").ticket();

        mvc.perform(approval(OPERATOR, "APPROVE", ticket)).andExpect(status().isForbidden());
        mvc.perform(approval(APPROVER, "REJECT", ticket)).andExpect(status().isBadRequest());
        mvc.perform(approval(APPROVER, "APPROVE", "")).andExpect(status().isBadRequest());
        assertUnchanged("ORD-1");
        mvc.perform(approval(APPROVER, "APPROVE", ticket))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("REFUND_RECORDED"));
        var order = orders.findByOrderId("ORD-1").orElseThrow();
        assertEquals("REFUNDED", order.getPaymentStatus());
        assertEquals("CANCELLED", order.getStatus());
        assertNull(order.getExpectedDelivery());

        mvc.perform(approval(APPROVER, "APPROVE", ticket))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("ALREADY_REFUNDED"));
    }

    @Test
    void requiresAuthenticationAndRejectsGetAndBlankPrompts() throws Exception {
        mvc.perform(post("/api/ai-support/refunds/ORD-1/preview"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/ai-support/refunds/ORD-1/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer wrong-token")
                        .contentType("application/json").content("{\"decision\":\"APPROVE\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/ai-support/supervisor").header(HttpHeaders.AUTHORIZATION, OPERATOR))
                .andExpect(status().isMethodNotAllowed());
        mvc.perform(get("/api/ai-support/refunds/ORD-1/approve").header(HttpHeaders.AUTHORIZATION, APPROVER))
                .andExpect(status().isMethodNotAllowed());
        mvc.perform(post("/api/ai-support/supervisor").header(HttpHeaders.AUTHORIZATION, OPERATOR)
                        .contentType("application/json").content("{\"message\":\" \"}"))
                .andExpect(status().isBadRequest());
        assertUnchanged("ORD-1");
    }

    @Test
    void checksLivePolicyAndPaymentAndDoesNotTreatUnpaidOrdersAsEligible() {
        String ticket = refunds.preview("ORD-1").ticket();
        var policy = policies.findAll().getFirst();
        policy.setEligible(false);
        policies.saveAndFlush(policy);
        assertConflict(() -> refunds.approve("ORD-1", ticket));
        assertUnchanged("ORD-1");

        policy.setEligible(true);
        policies.saveAndFlush(policy);
        saveOrder("ORD-3", "PENDING");
        assertFalse(refunds.checkEligibility("ORD-3").eligible());
        assertNull(refunds.preview("ORD-3").ticket());
        assertConflict(() -> refunds.approve("ORD-3", ticket));
        assertEquals("PENDING", orders.findByOrderId("ORD-3").orElseThrow().getPaymentStatus());
    }

    @Test
    void rejectsCrossOrderAndStaleAmountApprovals() {
        String ticket = refunds.preview("ord-1").ticket();
        assertConflict(() -> refunds.approve("ORD-2", ticket));
        assertUnchanged("ORD-2");
        var order = orders.findByOrderId("ORD-1").orElseThrow();
        order.setTotalAmount(new BigDecimal("651.00"));
        orders.saveAndFlush(order);
        assertConflict(() -> refunds.approve("ORD-1", ticket));
        assertUnchanged("ORD-1");
    }

    @Test
    void rejectsMissingAndAmbiguousPoliciesAndHandlesAbsentOrderAndShipment() throws Exception {
        savePolicy(true);
        assertFalse(refunds.checkEligibility("ORD-1").eligible());
        policies.deleteAll();
        assertFalse(refunds.checkEligibility("ORD-1").eligible());
        assertEquals("Order not found.", orderTools.getOrderStatus("ORD-99"));
        mvc.perform(post("/api/ai-support/refunds/ORD-99/preview").header(HttpHeaders.AUTHORIZATION, OPERATOR))
                .andExpect(status().isNotFound());
        assertTrue(shippingTools.trackShipment("ORD-1").contains("not available"));
        var shipment = new ShipmentTracking();
        shipment.setOrderId("ORD-1");
        shipment.setTrackingNumber("TEST-123");
        shipments.saveAndFlush(shipment);
        assertTrue(shippingTools.trackShipment("ORD-1").contains("TEST-123"));
    }

    @Test
    void exactlyOneConcurrentApprovalRecordsARefund() throws Exception {
        String ticket = refunds.preview("ORD-1").ticket();
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<String> approval = () -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrent test did not start");
                return refunds.approve("ORD-1", ticket).outcome();
            };
            var one = executor.submit(approval);
            var two = executor.submit(approval);
            boolean bothReady = ready.await(5, TimeUnit.SECONDS);
            start.countDown();
            assertTrue(bothReady);
            var results = Arrays.asList(one.get(10, TimeUnit.SECONDS), two.get(10, TimeUnit.SECONDS));
            assertEquals(1, results.stream().filter("REFUND_RECORDED"::equals).count());
            assertEquals(1, results.stream().filter("ALREADY_REFUNDED"::equals).count());
        }
    }

    @Test
    void orderToolsExposeOnlyReadOperations() {
        var methods = Arrays.stream(OrderTools.class.getDeclaredMethods())
                .filter(m -> m.isAnnotationPresent(Tool.class)).map(java.lang.reflect.Method::getName).toList();
        assertEquals(java.util.List.of("getOrderStatus"), methods);
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder approval(
            String role, String decision, String ticket) {
        return post("/api/ai-support/refunds/ORD-1/approve").header(HttpHeaders.AUTHORIZATION, role)
                .contentType("application/json")
                .content("{\"decision\":\"%s\",\"ticket\":\"%s\"}".formatted(decision, ticket));
    }

    private static void assertConflict(org.junit.jupiter.api.function.Executable operation) {
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class, operation).getStatusCode());
    }

    private void assertUnchanged(String orderId) {
        var order = orders.findByOrderId(orderId).orElseThrow();
        assertEquals("PAID", order.getPaymentStatus());
        assertEquals("DELAYED", order.getStatus());
        assertNotNull(order.getExpectedDelivery());
    }

    private void saveOrder(String id, String paymentStatus) {
        var order = new OrderEntity();
        order.setOrderId(id);
        order.setStatus("DELAYED");
        order.setPaymentStatus(paymentStatus);
        order.setExpectedDelivery(LocalDate.of(2026, 12, 20));
        order.setTotalAmount(new BigDecimal("500.00"));
        orders.saveAndFlush(order);
    }

    private void savePolicy(boolean eligible) {
        var policy = new RefundPolicy();
        policy.setOrderStatus("DELAYED");
        policy.setEligible(eligible);
        policy.setMessage("Demo policy.");
        policies.saveAndFlush(policy);
    }
}
