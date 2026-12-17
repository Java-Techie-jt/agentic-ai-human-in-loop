package com.javatechie.agents;

import com.javatechie.dto.RefundDecision;
import dev.langchain4j.agentic.Agent;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

public interface RefundAgent {

    @UserMessage("""
            Customer request:

            {{request}}

            Order information:

            {{orderDetails}}

            Determine the exact order ID
            from the order information.

            Use the refund tool with that ID to check
            whether this order is eligible for refund.

            Return only the refund decision
            and policy explanation.
            """)
    @Agent(
            outputKey = "refundDecision",
            description = """
                    Use this agent when the user asks
                    whether an order is eligible for refund.
                    This agent requires orderDetails first.
                    """
    )
    RefundDecision checkRefund(@V("request") String request, @V("orderDetails") String orderDetails);


}
