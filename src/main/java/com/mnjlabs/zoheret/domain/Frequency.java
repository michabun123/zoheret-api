package com.mnjlabs.zoheret.domain;

/** How often a visit repeats. MONTHLY means every four weeks, so the visit stays on the same weekday. */
public enum Frequency {
    ONE_TIME(0), WEEKLY(7), BIWEEKLY(14), MONTHLY(28);

    private final int stepDays;

    Frequency(int stepDays) {
        this.stepDays = stepDays;
    }

    public int stepDays() {
        return stepDays;
    }
}
