package com.ipguard.protection.api;

import com.ipguard.domain.protection.ProtectionObservation;
import com.ipguard.domain.protection.ProtectionProduct;
import com.ipguard.domain.protection.ProtectionRecord;
import com.ipguard.domain.protection.ProtectionType;
import com.ipguard.protection.api.ProtectionApiModels.ProtectionObservationResponse;
import com.ipguard.protection.api.ProtectionApiModels.ProtectionProductResponse;
import com.ipguard.protection.api.ProtectionApiModels.ProtectionRecordResponse;
import com.ipguard.protection.api.ProtectionApiModels.ProtectionTypeResponse;
import com.ipguard.product.api.AssociationDisclaimer;

public final class ProtectionApiMapper {
    private ProtectionApiMapper() { }

    public static ProtectionTypeResponse type(ProtectionType type) {
        return new ProtectionTypeResponse(type.getProtectionTypeId(), type.getCode(), type.getLabel(),
                type.getMechanismClass(), type.getDescription(), type.isActive());
    }

    public static ProtectionRecordResponse record(ProtectionRecord record, String jurisdictionCode,
                                                   ProtectionType type) {
        return new ProtectionRecordResponse(record.getProtectionRecordId(), jurisdictionCode,
                type.getCode(), type.getLabel(), record.getExternalIdentifier(), record.getTitle(),
                record.getAuthority(), record.isArchived(), record.getCreatedAt(), record.getUpdatedAt(),
                AssociationDisclaimer.TEXT);
    }

    public static ProtectionProductResponse product(ProtectionProduct association) {
        return new ProtectionProductResponse(association.getProtectionRecordId(), association.getProductId(),
                association.getAssociationBasis(), association.getSourceReferenceId(),
                association.getReviewState(), association.getCreatedAt(), AssociationDisclaimer.TEXT);
    }

    public static ProtectionObservationResponse observation(ProtectionObservation observation,
            String recordedBy, String verifiedBy, boolean superseded, Long supersededBy) {
        return new ProtectionObservationResponse(observation.getProtectionObservationId(),
                observation.getProtectionRecordId(), observation.getReportedStatus(), observation.getStartDate(),
                observation.getEndDate(), observation.getDateSemantics(), observation.getSourceReferenceId(),
                observation.getObservedAt(), observation.getRecordedAt(), observation.getRecordedByUserId(),
                recordedBy, observation.getVerificationState(), observation.getVerifiedByUserId(), verifiedBy,
                observation.getVerifiedAt(), observation.getSupersedesObservationId(),
                observation.getCorrectionReason(), superseded, supersededBy, AssociationDisclaimer.TEXT);
    }
}
