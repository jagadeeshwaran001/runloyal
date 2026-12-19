package com.runloyal.booking.rule;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(1)
public class ActiveServiceRule implements AvailabilityRule {
    @Override
    public RuleResult evaluate(AvailabilityEvaluationContext ctx) {
        if (!"ACTIVE".equalsIgnoreCase(ctx.catalogContext().serviceStatus())) {
            return RuleResult.fail("Service is inactive and cannot be booked");
        }
        return RuleResult.ok();
    }
}
