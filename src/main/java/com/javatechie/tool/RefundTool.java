package com.javatechie.tool;

import com.javatechie.dto.RefundDecision;
import com.javatechie.service.RefundService;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.stereotype.Component;

@Component
public class RefundTool {

    private final RefundService refundService;

    public RefundTool(RefundService refundService) {
        this.refundService = refundService;
    }

    @Tool("Check whether the stored order is eligible for a refund using its order ID")
    public RefundDecision checkRefundEligibility(String orderId) {
        return refundService.checkEligibility(orderId);
    }
}
