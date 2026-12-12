package com.ipguard.patent.api;

public final class JurisdictionApiModels {
    private JurisdictionApiModels() { }

    public record JurisdictionResponse(Long id, String code, String name) { }
}
