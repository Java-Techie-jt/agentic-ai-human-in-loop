package com.javatechie.controller;

import com.javatechie.service.JavaTechieAIAgent;
import com.javatechie.service.OrderSupportAIAgent;
import dev.langchain4j.agentic.supervisor.SupervisorAgent;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/ai-support")
public class AiSupportController {
    private final JavaTechieAIAgent agent;
    private final OrderSupportAIAgent orderSupportAgent;
    private final SupervisorAgent supervisor;

    public AiSupportController(JavaTechieAIAgent agent, OrderSupportAIAgent orderSupportAgent,
                               SupervisorAgent supervisor) {
        this.agent = agent;
        this.orderSupportAgent = orderSupportAgent;
        this.supervisor = supervisor;
    }

    @PostMapping
    public String chat(@RequestBody ChatRequest request) {
        return agent.chat(message(request));
    }

    @PostMapping("/order")
    public String orderSupport(@RequestBody ChatRequest request) {
        return orderSupportAgent.chat(message(request));
    }

    @PostMapping("/supervisor")
    public String supervisorSupport(@RequestBody ChatRequest request) {
        return supervisor.invoke(message(request));
    }

    private static String message(ChatRequest request) {
        if (request.message() == null || request.message().isBlank() || request.message().length() > 4000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "message must contain 1–4000 characters");
        }
        return request.message();
    }

    public record ChatRequest(String message) {}
}
