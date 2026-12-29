package com.mnjlabs.zoheret.service;

import com.mnjlabs.zoheret.domain.ClientProfile;
import com.mnjlabs.zoheret.dto.ClientDtos.ClientProfileDto;
import com.mnjlabs.zoheret.exception.ApiException;
import com.mnjlabs.zoheret.exception.ErrorCode;
import com.mnjlabs.zoheret.repository.ClientProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class ClientService {
    private final ClientProfileRepository clients;
    private final CityService cities;

    public ClientService(ClientProfileRepository clients, CityService cities) {
        this.clients = clients;
        this.cities = cities;
    }

    @Transactional(readOnly = true)
    public ClientProfileDto get(UUID userId) {
        return toDto(find(userId));
    }

    @Transactional
    public ClientProfileDto update(UUID userId, ClientProfileDto request) {
        cities.requireKnown(List.of(request.cityCode()));
        ClientProfile p = find(userId);
        p.setCityCode(request.cityCode());
        p.setAddress(request.address().strip());
        p.setLatitude(request.latitude());
        p.setLongitude(request.longitude());
        p.setPreferredDay(request.preferredDay());
        p.setPreferredTime(request.preferredTime());
        p.setDurationMinutes(request.durationMinutes());
        p.setFrequency(request.frequency());
        return toDto(p);
    }

    private ClientProfile find(UUID userId) {
        return clients.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Profile not found"));
    }

    private static ClientProfileDto toDto(ClientProfile p) {
        return new ClientProfileDto(p.getCityCode(), p.getAddress(), p.getLatitude(), p.getLongitude(),
                p.getPreferredDay(), p.getPreferredTime(), p.getDurationMinutes(), p.getFrequency());
    }
}
