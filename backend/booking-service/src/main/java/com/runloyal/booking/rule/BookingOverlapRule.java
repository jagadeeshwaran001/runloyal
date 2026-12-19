package com.runloyal.booking.rule;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(5)
public class BookingOverlapRule implements AvailabilityRule {
    @Override
    public RuleResult evaluate(AvailabilityEvaluationContext ctx) {
        boolean overlaps = ctx.existingConfirmedBookings().stream()
                .anyMatch(existing -> existing.overlaps(ctx.candidateSlot()));
        return overlaps
                ? RuleResult.fail("Staff member already has an overlapping confirmed booking")
                : RuleResult.ok();
    }
}
