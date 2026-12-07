package com.ipguard.product.api;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonSetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class ProductPatentAssociationModels {
    private ProductPatentAssociationModels() { }

    public static class CreateRequest {
        @NotNull @Positive private Long patentId;
        @NotBlank @Size(max = 40) private String associationType;
        private String rationale;
        @Positive private Long sourceReferenceId;
        public CreateRequest() { }
        public Long getPatentId() { return patentId; }
        public String getAssociationType() { return associationType; }
        public String getRationale() { return rationale; }
        public Long getSourceReferenceId() { return sourceReferenceId; }
        public void setPatentId(Long patentId) { this.patentId = patentId; }
        public void setAssociationType(String associationType) { this.associationType = associationType; }
        public void setRationale(String rationale) { this.rationale = rationale; }
        public void setSourceReferenceId(Long sourceReferenceId) { this.sourceReferenceId = sourceReferenceId; }
        @JsonAnySetter public void rejectUnexpectedProperty(String name, Object value) {
            throw new IllegalArgumentException("Property '" + name + "' is not writable for association creation.");
        }
    }

    public static class UpdateRequest {
        private String rationale;
        @Positive private Long sourceReferenceId;
        private boolean rationaleProvided;
        private boolean sourceReferenceProvided;
        public UpdateRequest() { }
        public String getRationale() { return rationale; }
        public Long getSourceReferenceId() { return sourceReferenceId; }
        public boolean isRationaleProvided() { return rationaleProvided; }
        public boolean isSourceReferenceProvided() { return sourceReferenceProvided; }
        @JsonSetter("rationale") public void setRationale(String rationale) {
            this.rationale = rationale;
            this.rationaleProvided = true;
        }
        @JsonSetter("sourceReferenceId") public void setSourceReferenceId(Long sourceReferenceId) {
            this.sourceReferenceId = sourceReferenceId;
            this.sourceReferenceProvided = true;
        }
        @JsonAnySetter public void rejectUnexpectedProperty(String name, Object value) {
            throw new IllegalArgumentException("Property '" + name + "' is not writable for association updates.");
        }
    }

    public record DecisionRequest(@NotBlank @Pattern(regexp = "CONFIRMED|REJECTED") String decision) { }
    public record SourceReferenceSummary(Long id, String sourceName, String sourceType, String citation, String uri) { }

    public record AssociationResponse(Long id, Long productId, String productCode, String productName,
            String productStatus, String ingredient, String strength, String dosageForm,
            String route, String developmentCode, Long patentId, String jurisdictionCode, String recordKind,
            String normalizedIdentifier, String identifierDisplay, String patentTitle, String applicant,
            String owner, java.time.LocalDate filingDate, java.time.LocalDate publicationDate,
            java.time.LocalDate grantDate, boolean patentArchived,
            String associationType, String rationale, String reviewState,
            SourceReferenceSummary sourceReference, Long createdByUserId, String createdBy,
            Instant createdAt, Instant updatedAt, String disclaimer) { }

    public record AssociationPageResponse(List<AssociationResponse> content, int pageNumber, int pageSize,
            long totalElements, int totalPages, String disclaimer) { }
}
