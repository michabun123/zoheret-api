package com.mnjlabs.zoheret.config;

import jakarta.validation.constraints.*;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.convert.DurationUnit;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import java.time.Duration;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Validated
@ConfigurationProperties("app")
public record AppProperties(@NotNull ZoneId zone, List<String> corsOrigins, @NotNull @Valid Jwt jwt,
                            @NotNull @Valid Push push, @NotNull @Valid RateLimit rateLimit) {

    public record Jwt(@NotNull @Size(min = 32, message = "JWT_SECRET must have at least 32 characters") String secret,
                      @NotNull @DurationUnit(ChronoUnit.DAYS) Duration ttl) {
    }

    public record Push(String publicKey, String privateKey, String subject, @NotNull List<String> allowedHosts) {
        public boolean enabled() {
            return publicKey != null && !publicKey.isBlank() && privateKey != null && !privateKey.isBlank();
        }
    }

    public record RateLimit(@Min(1) int authPerMinute, @Min(1) int writesPerMinute) {
    }
}
