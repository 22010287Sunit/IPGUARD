package com.ipguard.patent.api;

import com.ipguard.domain.patent.PatentRecord;
import com.ipguard.domain.patent.SourceReference;
import com.ipguard.patent.api.PatentApiModels.PatentRecordResponse;
import com.ipguard.patent.api.PatentApiModels.SourceReferenceResponse;

public final class PatentApiMapper {
    private PatentApiMapper() { }
    public static PatentRecordResponse response(PatentRecord patent, String jurisdictionCode) {
        return new PatentRecordResponse(patent.getPatentId(), jurisdictionCode, patent.getRecordKind(),
                patent.getNormalizedIdentifier(), patent.getIdentifierDisplay(), patent.getTitle(),
                patent.getApplicant(), patent.getOwner(), patent.getFilingDate(), patent.getPublicationDate(),
                patent.getGrantDate(), patent.isArchived(), patent.getCreatedAt(), patent.getUpdatedAt());
    }
    public static SourceReferenceResponse response(SourceReference source) {
        return new SourceReferenceResponse(source.getSourceReferenceId(), source.getDataProviderId(),
                source.getSourceName(), source.getSourceType(), source.getUri(), source.getReferenceIdentifier(),
                source.getRetrievedAt(), source.getEffectiveDate(), source.getCitation(), source.getContentHash(),
                source.getNotes());
    }
}
