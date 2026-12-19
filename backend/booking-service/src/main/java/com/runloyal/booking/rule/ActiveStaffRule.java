package com.runloyal.booking.rule;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(2)
public class ActiveStaffRule implements AvailabilityRule {
    @Override
    public RuleResult evaluate(AvailabilityEvaluationContext ctx) {
        if (!"ACTIVE".equalsIgnoreCase(ctx.staff().status())) {
            return RuleResult.fail("Staff member is inactive");
        }
        return RuleResult.ok();
    }
}
