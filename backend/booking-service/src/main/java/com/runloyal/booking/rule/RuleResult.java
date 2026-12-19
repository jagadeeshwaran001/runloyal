package com.runloyal.booking.rule;

public record RuleResult(boolean eligible, String reason) {
    public static RuleResult ok() {
        return new RuleResult(true, null);
    }

    public static RuleResult fail(String reason) {
        return new RuleResult(false, reason);
    }
}
