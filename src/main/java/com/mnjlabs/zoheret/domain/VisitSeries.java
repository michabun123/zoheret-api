package com.mnjlabs.zoheret.domain;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Stream;

/** A visit and its repetitions. Pure date arithmetic, so it can be tested without a database. */
public record VisitSeries(LocalDate startDate, LocalTime startTime, int durationMinutes, Frequency frequency) {

    /** True if at least one visit of this series overlaps a visit of the other one. */
    public boolean conflictsWith(VisitSeries other) {
        return timesOverlap(other) && shareADate(other);
    }

    public List<LocalDate> datesBetween(LocalDate from, LocalDate to) {
        if (frequency == Frequency.ONE_TIME) {
            return startDate.isBefore(from) || startDate.isAfter(to) ? List.of() : List.of(startDate);
        }
        long step = frequency.stepDays();
        long missed = Math.max(0, ChronoUnit.DAYS.between(startDate, from));
        LocalDate first = startDate.plusDays(Math.ceilDiv(missed, step) * step);
        return Stream.iterate(first, d -> !d.isAfter(to), d -> d.plusDays(step)).toList();
    }

    public int startMinute() {
        return startTime.toSecondOfDay() / 60;
    }

    public int endMinute() {
        return startMinute() + durationMinutes;
    }

    private boolean timesOverlap(VisitSeries other) {
        return startMinute() < other.endMinute() && other.startMinute() < endMinute();
    }

    private boolean shareADate(VisitSeries other) {
        long gap = ChronoUnit.DAYS.between(startDate, other.startDate);
        int a = frequency.stepDays();
        int b = other.frequency.stepDays();
        if (a == 0 && b == 0) {
            return gap == 0;
        }
        if (a == 0) {
            return gap <= 0 && gap % b == 0;
        }
        if (b == 0) {
            return gap >= 0 && gap % a == 0;
        }
        // Two endless series meet some day exactly when their gap is a multiple of the common step;
        // every step divides the longer ones (7, 14, 28), so the common step is the shorter one.
        return gap % Math.min(a, b) == 0;
    }
}
