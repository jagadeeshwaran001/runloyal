package com.runloyal.booking.rule;

/**
 * Open/Closed Specification interface for staff availability eligibility.
 * New rules can be added as Spring @Component beans without modifying the engine.
 */
public interface AvailabilityRule {
    RuleResult evaluate(AvailabilityEvaluationContext context);
}
