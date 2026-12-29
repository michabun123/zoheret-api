package com.mnjlabs.zoheret.service;

import com.mnjlabs.zoheret.domain.City;
import com.mnjlabs.zoheret.dto.CityDtos.CityResponse;
import com.mnjlabs.zoheret.exception.ApiException;
import com.mnjlabs.zoheret.exception.ErrorCode;
import com.mnjlabs.zoheret.repository.CityRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class CityService {
    private static final Logger log = LoggerFactory.getLogger(CityService.class);

    private final CityRepository cities;
    private final Clock clock;

    public CityService(CityRepository cities, Clock clock) {
        this.cities = cities;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<CityResponse> all() {
        return cities.findAll(Sort.by("nameHe")).stream().map(CityResponse::of).toList();
    }

    /** Adds a place missing from the list, or returns the existing one if the name is known in any language. */
    @Transactional
    public CityResponse add(String rawName, UUID userId) {
        String name = rawName.strip().replaceAll("\\s+", " ");
        return CityResponse.of(cities.findByAnyName(name).orElseGet(() -> {
            City city = new City();
            city.setCode("u-" + UUID.randomUUID());
            city.setNameHe(name);
            city.setNameRu(name);
            city.setNameEn(name);
            city.setAddedBy(userId);
            city.setCreatedAt(clock.instant());
            log.info("City {} added by {}", city.getCode(), userId);
            return cities.save(city);
        }));
    }

    @Transactional(readOnly = true)
    public void requireKnown(Collection<String> codes) {
        Set<String> wanted = Set.copyOf(codes);
        if (cities.findAllById(wanted).size() != wanted.size()) {
            throw new ApiException(ErrorCode.CITY_UNKNOWN, "Unknown city");
        }
    }
}
