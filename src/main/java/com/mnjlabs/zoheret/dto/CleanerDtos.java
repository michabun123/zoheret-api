package com.mnjlabs.zoheret.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.*;

import com.mnjlabs.zoheret.domain.CityPrice;
import com.mnjlabs.zoheret.domain.ContactMethod;
import com.mnjlabs.zoheret.domain.Language;
import com.mnjlabs.zoheret.domain.WorkDay;
import com.mnjlabs.zoheret.dto.RatingDtos.RatingSummary;
import jakarta.validation.Valid;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class CleanerDtos {
    private CleanerDtos() {
    }

    public record CityPriceDto(@NotBlank String cityCode, @Min(20) @Max(500) int pricePerHour,
                               @Min(0) @Max(500) int transportPrice) {
        public static CityPriceDto of(CityPrice c) {
            return new CityPriceDto(c.cityCode(), c.pricePerHour(), c.transportPrice());
        }
    }

    public record WorkDayDto(@NotNull DayOfWeek dayOfWeek, @NotNull @JsonFormat(pattern = "HH:mm") LocalTime startTime,
                             @NotNull @JsonFormat(pattern = "HH:mm") LocalTime endTime) {
        @AssertTrue(message = "end must be after start")
        @com.fasterxml.jackson.annotation.JsonIgnore
        public boolean isOrdered() {
            return startTime == null || endTime == null || endTime.isAfter(startTime);
        }

        public static WorkDayDto of(WorkDay d) {
            return new WorkDayDto(d.dayOfWeek(), d.startTime(), d.endTime());
        }
    }

    public record CleanerProfileRequest(
            @NotNull @Size(max = 600) String about,
            @NotEmpty Set<@NotNull Language> languages,
            @NotEmpty @Size(max = 40) List<@Valid @NotNull CityPriceDto> cities,
            @NotNull @Size(max = 7) List<@Valid @NotNull WorkDayDto> workDays,
            @NotNull ContactMethod contactMethod,
            @NotNull @JsonFormat(pattern = "HH:mm") LocalTime contactFrom,
            @NotNull @JsonFormat(pattern = "HH:mm") LocalTime contactTo,
            boolean visible) {

        @AssertTrue(message = "end must be after start")
        @com.fasterxml.jackson.annotation.JsonIgnore
        public boolean isContactHoursOrdered() {
            return contactFrom == null || contactTo == null || contactTo.isAfter(contactFrom);
        }
    }

    /** What the owner sees; complete = false until at least one city, language and work day are filled in. */
    public record CleanerProfileResponse(String about, Set<Language> languages, List<CityPriceDto> cities,
                                         List<WorkDayDto> workDays, ContactMethod contactMethod,
                                         @JsonFormat(pattern = "HH:mm") LocalTime contactFrom,
                                         @JsonFormat(pattern = "HH:mm") LocalTime contactTo, boolean visible,
                                         boolean complete) {
    }

    /** What anyone can see in search: no phone and no WhatsApp. */
    public record PublicCleanerResponse(UUID id, String name, String about, Set<Language> languages,
                                        List<CityPriceDto> cities, List<WorkDayDto> workDays,
                                        RatingSummary rating) {
    }

    public record SearchResultResponse(PublicCleanerResponse cleaner, int pricePerHour, int transportPrice,
                                       int visitTotal) {
    }

    public record DayOffRequest(@NotNull LocalDate day) {
    }

    public record CalendarEntry(LocalDate date, @JsonFormat(pattern = "HH:mm") LocalTime startTime, int durationMinutes,
                                UUID bookingId, String cityCode, boolean confirmed) {
    }

    public record CalendarResponse(List<CalendarEntry> visits, List<LocalDate> daysOff, List<WorkDayDto> workDays) {
    }
}
