package com.mnjlabs.zoheret.controller;

import com.mnjlabs.zoheret.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import com.mnjlabs.zoheret.dto.CityDtos.*;
import com.mnjlabs.zoheret.service.CityService;

import java.util.List;

import static com.mnjlabs.zoheret.controller.CurrentUser.id;

@RestController
@RequestMapping("/api/v1/cities")
public class CityController {
    private final CityService cities;

    public CityController(CityService cities) {
        this.cities = cities;
    }

    @GetMapping
    public List<CityResponse> all() {
        return cities.all();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CityResponse> add(@AuthenticationPrincipal Jwt token, @Valid @RequestBody AddCityRequest request) {
        return ApiResponse.ok("Added", cities.add(request.name(), id(token)));
    }
}
