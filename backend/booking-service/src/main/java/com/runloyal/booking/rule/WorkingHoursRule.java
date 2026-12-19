package com.runloyal.booking.rule;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalTime;
import java.time.ZonedDateTime;

@Component
@Order(3)
public class WorkingHoursRule implements AvailabilityRule {
    @Override
    public RuleResult evaluate(AvailabilityEvaluationContext ctx) {
        ZonedDateTime localStart = ctx.candidateSlot().start().atZone(ctx.tenantZone());
        ZonedDateTime localEnd = ctx.candidateSlot().end().atZone(ctx.tenantZone());

        if (!localStart.toLocalDate().equals(localEnd.toLocalDate())) {
            return RuleResult.fail("Booking slot crosses midnight in tenant timezone");
        }

        short dayOfWeek = (short) localStart.getDayOfWeek().getValue();
        LocalTime startTime = localStart.toLocalTime();
        LocalTime endTime = localEnd.toLocalTime();

        boolean fitsWorkingWindow = ctx.staff().windows().stream()
                .filter(w -> w.dayOfWeek() == dayOfWeek && "WORKING".equalsIgnoreCase(w.type()))
                .anyMatch(w -> !startTime.isBefore(w.startTime()) && !endTime.isAfter(w.endTime()));

        return fitsWorkingWindow
                ? RuleResult.ok()
                : RuleResult.fail("Slot falls outside staff working hours");
    }
}
