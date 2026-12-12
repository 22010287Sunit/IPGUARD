package com.ipguard.patent.api;

import com.ipguard.patent.api.JurisdictionApiModels.JurisdictionResponse;
import com.ipguard.patent.service.JurisdictionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/jurisdictions")
public class JurisdictionController {
    private final JurisdictionService jurisdictions;

    public JurisdictionController(JurisdictionService jurisdictions) {
        this.jurisdictions = jurisdictions;
    }

    @GetMapping
    public List<JurisdictionResponse> list() {
        return jurisdictions.listActive();
    }
}
