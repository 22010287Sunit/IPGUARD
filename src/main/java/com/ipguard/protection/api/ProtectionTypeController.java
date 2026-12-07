package com.ipguard.protection.api;

import com.ipguard.protection.api.ProtectionApiModels.ProtectionTypeResponse;
import com.ipguard.protection.service.ProtectionRecordService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/protection-types")
public class ProtectionTypeController {
    private final ProtectionRecordService protections;

    public ProtectionTypeController(ProtectionRecordService protections) { this.protections = protections; }

    @GetMapping
    public List<ProtectionTypeResponse> list(Authentication authentication) {
        return protections.types(authentication);
    }
}
