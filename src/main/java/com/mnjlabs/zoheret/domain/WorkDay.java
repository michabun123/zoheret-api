package com.mnjlabs.zoheret.domain;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import java.time.DayOfWeek;
import java.time.LocalTime;

/** Working hours on one day of the week. */
@Embeddable
public record WorkDay(@Enumerated(EnumType.STRING) DayOfWeek dayOfWeek, LocalTime startTime, LocalTime endTime) {

    public boolean covers(VisitSeries visit) {
        return visit.startDate().getDayOfWeek() == dayOfWeek
                && visit.startMinute() >= startTime.toSecondOfDay() / 60
                && visit.endMinute() <= endTime.toSecondOfDay() / 60;
    }
}
