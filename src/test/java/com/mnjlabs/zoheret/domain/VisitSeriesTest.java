package com.mnjlabs.zoheret.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;

class VisitSeriesTest {

    private static VisitSeries visit(String date, String time, int minutes, Frequency frequency) {
        return new VisitSeries(LocalDate.parse(date), LocalTime.parse(time), minutes, frequency);
    }

    @ParameterizedTest
    @CsvSource({
            // one-time against one-time: only the same day matters
            "2027-01-03, ONE_TIME, 2027-01-03, ONE_TIME, true",
            "2027-01-03, ONE_TIME, 2027-01-10, ONE_TIME, false",
            // a weekly visit blocks later one-time visits on its weekday, not earlier ones
            "2027-01-03, WEEKLY,   2027-01-17, ONE_TIME, true",
            "2027-01-17, WEEKLY,   2027-01-03, ONE_TIME, false",
            "2027-01-03, WEEKLY,   2027-01-18, ONE_TIME, false",
            // every two weeks leaves the week in between free
            "2027-01-03, BIWEEKLY, 2027-01-10, ONE_TIME, false",
            "2027-01-03, BIWEEKLY, 2027-01-10, BIWEEKLY, false",
            "2027-01-03, BIWEEKLY, 2027-01-17, BIWEEKLY, true",
            "2027-01-03, BIWEEKLY, 2027-01-10, WEEKLY,   true",
            "2027-01-03, MONTHLY,  2027-01-17, BIWEEKLY, true",
            "2027-01-03, MONTHLY,  2027-01-10, BIWEEKLY, false",
            "2027-01-03, MONTHLY,  2027-01-17, MONTHLY,  false",
    })
    void repeatingVisitsConflictOnlyWhenTheyShareADate(String d1, Frequency f1, String d2, Frequency f2, boolean expected) {
        VisitSeries a = visit(d1, "09:00", 180, f1);
        VisitSeries b = visit(d2, "10:00", 180, f2);
        assertThat(a.conflictsWith(b)).isEqualTo(expected);
        assertThat(b.conflictsWith(a)).isEqualTo(expected);
    }

    @Test
    void visitsThatOnlyTouchDoNotConflict() {
        assertThat(visit("2027-01-03", "09:00", 180, Frequency.WEEKLY)
                .conflictsWith(visit("2027-01-03", "12:00", 60, Frequency.WEEKLY))).isFalse();
    }

    @Test
    void datesStayOnTheSeriesEvenWhenTheRangeStartsLater() {
        assertThat(visit("2027-01-03", "09:00", 60, Frequency.BIWEEKLY)
                .datesBetween(LocalDate.parse("2027-01-10"), LocalDate.parse("2027-02-14")))
                .containsExactly(LocalDate.parse("2027-01-17"), LocalDate.parse("2027-01-31"), LocalDate.parse("2027-02-14"));
    }

    @Test
    void visitPastMidnightDoesNotFitAnyWorkDay() {
        WorkDay sunday = new WorkDay(java.time.DayOfWeek.SUNDAY, LocalTime.of(8, 0), LocalTime.of(23, 59));
        assertThat(sunday.covers(visit("2027-01-03", "22:00", 180, Frequency.ONE_TIME))).isFalse();
        assertThat(sunday.covers(visit("2027-01-03", "08:00", 180, Frequency.ONE_TIME))).isTrue();
    }
}
