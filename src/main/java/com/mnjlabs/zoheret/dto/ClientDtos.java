package com.mnjlabs.zoheret.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.*;

import com.mnjlabs.zoheret.domain.Frequency;

import java.time.DayOfWeek;
import java.time.LocalTime;

public final class ClientDtos {
    private ClientDtos() {
    }

    /** The client's home and usual wishes; they pre-fill the search and every new request. */
    public record ClientProfileDto(@NotBlank String cityCode, @NotNull @Size(max = 200) String address,
                                   @DecimalMin("-90") @DecimalMax("90") Double latitude,
                                   @DecimalMin("-180") @DecimalMax("180") Double longitude,
                                   DayOfWeek preferredDay, @JsonFormat(pattern = "HH:mm") LocalTime preferredTime,
                                   @Min(60) @Max(720) Integer durationMinutes, Frequency frequency) {
    }
}
