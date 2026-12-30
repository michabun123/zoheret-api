package com.mnjlabs.zoheret.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.*;

import com.mnjlabs.zoheret.domain.BookingStatus;
import com.mnjlabs.zoheret.domain.ContactMethod;
import com.mnjlabs.zoheret.domain.Frequency;
import com.mnjlabs.zoheret.domain.VisitSeries;
import com.mnjlabs.zoheret.dto.RatingDtos.RatingSummary;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public final class BookingDtos {
    private BookingDtos() {
    }

    /** The address is optional here; it becomes a must once she agrees, see {@link AddressRequest}. resend: send a waiting request once more. */
    public record BookingRequest(@NotNull UUID cleanerId, @NotBlank String cityCode,
                                 @Size(max = 200) String address,
                                 @DecimalMin("-90") @DecimalMax("90") Double latitude,
                                 @DecimalMin("-180") @DecimalMax("180") Double longitude,
                                 @NotNull LocalDate startDate, @NotNull @JsonFormat(pattern = "HH:mm") LocalTime startTime,
                                 @Min(60) @Max(720) int durationMinutes, @NotNull Frequency frequency,
                                 @Size(max = 500) String note, boolean resend) {
        public VisitSeries series() {
            return new VisitSeries(startDate, startTime, durationMinutes, frequency);
        }
    }

    public record AddressRequest(@NotBlank @Size(max = 200) String address,
                                 @DecimalMin("-90") @DecimalMax("90") Double latitude,
                                 @DecimalMin("-180") @DecimalMax("180") Double longitude) {
    }

    /** Present only while the booking is accepted. Contact hours and method exist for the cleaning lady only. */
    public record ContactResponse(String name, String phone, String whatsapp, ContactMethod preferredMethod,
                                  @JsonFormat(pattern = "HH:mm") LocalTime contactFrom,
                                  @JsonFormat(pattern = "HH:mm") LocalTime contactTo) {
    }

    /** The exact place. The client always sees their own; the cleaning lady only after she agreed. */
    public record LocationResponse(String address, Double latitude, Double longitude, String googleMapsUrl) {
    }

    /**
     * cleanerName is public (it is shown in search); the client's name is only in contact.
     * addressNeeded: she agreed, and the client still has to give the address.
     * otherRating: average of the other side, so that she can see it before she answers.
     */
    public record BookingResponse(UUID id, BookingStatus status, String cleanerName, UUID cleanerId, String cityCode,
                                  LocalDate startDate, @JsonFormat(pattern = "HH:mm") LocalTime startTime,
                                  int durationMinutes, Frequency frequency, String note, int pricePerHour,
                                  int transportPrice, int visitTotal, ContactResponse contact,
                                  LocationResponse location, boolean addressNeeded, boolean canRate,
                                  Integer myRating, RatingSummary otherRating, Instant createdAt) {
    }
}
