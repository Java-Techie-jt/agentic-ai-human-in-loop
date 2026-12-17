package com.javatechie.controller;

import com.javatechie.service.RefundService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/ai-support/refunds")
public class RefundController {
    private final RefundService refunds;

    public RefundController(RefundService refunds) {
        this.refunds = refunds;
    }

    @PostMapping("/{orderId}/preview")
    public RefundService.RefundPreview preview(@PathVariable String orderId) {
        return refunds.preview(orderId);
    }

    @PostMapping("/{orderId}/approve")
    public RefundService.RefundResult approve(@PathVariable String orderId,
                                             @RequestAttribute("refundApprover") boolean approver,
                                             @RequestBody Approval approval) {
        if (!approver) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        if (!"APPROVE".equals(approval.decision()) || approval.ticket() == null
                || approval.ticket().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Explicit approval and a preview ticket are required.");
        }
        return refunds.approve(orderId, approval.ticket());
    }

    public record Approval(String decision, String ticket) {}
}
