package com.ipguard.product.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class ProductApiModels {
    private ProductApiModels() { }

    public record ProductRequest(
            @NotBlank @Size(max = 100) String productCode,
            @NotBlank @Size(max = 250) String name,
            @Size(max = 250) String ingredient,
            @Size(max = 100) String strength,
            @Size(max = 100) String dosageForm,
            @Size(max = 100) String route,
            @Size(max = 100) String developmentCode) { }

    public record ProductResponse(Long id, String productCode, String name, String ingredient,
                                  String strength, String dosageForm, String route,
                                  String developmentCode, String status, Instant createdAt, Instant updatedAt) { }

    public record ProductSummary(Long id, String productCode, String name, String status) { }

    public record PatentSummary(Long id, String jurisdictionCode, String recordKind,
                                String identifierDisplay, String title, boolean archived) { }

    public record PortfolioRequest(@NotBlank @Size(max = 200) String name, String description) { }

    public record PortfolioResponse(Long id, String name, String description, String status,
                                    List<ProductSummary> products, Instant createdAt, Instant updatedAt,
                                    List<PatentSummary> patents) { }

    public record PageResponse<T>(List<T> content, int pageNumber, int pageSize,
                                  long totalElements, int totalPages) { }
}
