package com.runloyal.booking.rule;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalTime;
import java.time.ZonedDateTime;

@Component
@Order(4)
public class BreakExclusionRule implements AvailabilityRule {
    @Override
    public RuleResult evaluate(AvailabilityEvaluationContext ctx) {
        ZonedDateTime localStart = ctx.candidateSlot().start().atZone(ctx.tenantZone());
        ZonedDateTime localEnd = ctx.candidateSlot().end().atZone(ctx.tenantZone());
        short dayOfWeek = (short) localStart.getDayOfWeek().getValue();
        LocalTime startTime = localStart.toLocalTime();
        LocalTime endTime = localEnd.toLocalTime();

        boolean crossesBreak = ctx.staff().windows().stream()
                .filter(w -> w.dayOfWeek() == dayOfWeek
                        && ("BREAK".equalsIgnoreCase(w.type()) || "UNAVAILABLE".equalsIgnoreCase(w.type())))
                .anyMatch(w -> startTime.isBefore(w.endTime()) && endTime.isAfter(w.startTime()));

        return crossesBreak
                ? RuleResult.fail("Slot overlaps a staff break or unavailable period")
                : RuleResult.ok();
    }
}
