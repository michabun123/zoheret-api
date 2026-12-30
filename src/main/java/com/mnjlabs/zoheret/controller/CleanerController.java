package com.mnjlabs.zoheret.controller;

import com.mnjlabs.zoheret.domain.Frequency;
import com.mnjlabs.zoheret.domain.Language;
import com.mnjlabs.zoheret.dto.CleanerDtos.*;
import com.mnjlabs.zoheret.service.SearchService;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Public search; no phone numbers here. */
@RestController
@RequestMapping("/api/v1/cleaners")
public class CleanerController {
    private final SearchService search;

    public CleanerController(SearchService search) {
        this.search = search;
    }

    @GetMapping
    public List<SearchResultResponse> search(@RequestParam String city,
                                             @RequestParam(required = false) LocalDate date,
                                             @RequestParam(required = false) LocalTime time,
                                             @RequestParam(defaultValue = "180") @Min(60) @Max(720) int durationMinutes,
                                             @RequestParam(defaultValue = "ONE_TIME") Frequency frequency,
                                             @RequestParam(required = false) Set<Language> languages,
                                             @RequestParam(defaultValue = "0") @DecimalMin("0") @DecimalMax("5") double minRating) {
        return search.search(new SearchService.Criteria(city, date, time, durationMinutes, frequency,
                languages == null ? Set.of() : languages, minRating));
    }

    @GetMapping("/{id}")
    public PublicCleanerResponse get(@PathVariable UUID id) {
        return search.get(id);
    }
}
