package com.ipguard.patent.service;

import com.ipguard.domain.patent.Jurisdiction;
import com.ipguard.patent.api.JurisdictionApiModels.JurisdictionResponse;
import com.ipguard.repository.patent.JurisdictionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class JurisdictionService {
    private final JurisdictionRepository jurisdictions;

    public JurisdictionService(JurisdictionRepository jurisdictions) {
        this.jurisdictions = jurisdictions;
    }

    @Transactional(readOnly = true)
    public List<JurisdictionResponse> listActive() {
        return jurisdictions.findAllByActiveTrueOrderByCodeAsc().stream()
                .map(JurisdictionService::response)
                .toList();
    }

    private static JurisdictionResponse response(Jurisdiction jurisdiction) {
        return new JurisdictionResponse(jurisdiction.getJurisdictionId(), jurisdiction.getCode(), jurisdiction.getName());
    }
}
