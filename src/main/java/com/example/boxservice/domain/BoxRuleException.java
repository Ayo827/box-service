package com.example.boxservice.domain;

/** A request that is well formed but that a box rule does not allow. */
public abstract class BoxRuleException extends RuntimeException {

    protected BoxRuleException(String message) {
        super(message);
    }

    public static class WeightLimitExceeded extends BoxRuleException {
        public WeightLimitExceeded(String message) {
            super(message);
        }
    }

    public static class LowBattery extends BoxRuleException {
        public LowBattery(String message) {
            super(message);
        }
    }

    public static class IllegalState extends BoxRuleException {
        public IllegalState(String message) {
            super(message);
        }
    }
}
