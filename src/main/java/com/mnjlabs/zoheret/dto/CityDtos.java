package com.mnjlabs.zoheret.dto;

import jakarta.validation.constraints.*;

import com.mnjlabs.zoheret.domain.City;

public final class CityDtos {
    private CityDtos() {
    }

    public record AddCityRequest(
            @NotBlank @Size(min = 2, max = 60)
            @Pattern(regexp = "[\\p{L}\\p{M} '\"׳״.\\-]+", message = "letters only") String name) {
    }

    public record CityResponse(String code, String nameHe, String nameRu, String nameEn) {
        public static CityResponse of(City c) {
            return new CityResponse(c.getCode(), c.getNameHe(), c.getNameRu(), c.getNameEn());
        }
    }
}
