CREATE TABLE counsel_firm (
    counsel_firm_id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(250) NOT NULL,
    status VARCHAR(20) NOT NULL,
    contact_metadata JSON NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_counsel_firm PRIMARY KEY (counsel_firm_id),
    CONSTRAINT uq_counsel_firm_name UNIQUE (name),
    CONSTRAINT chk_counsel_firm_status CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    INDEX ix_counsel_firm_status (status)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE legal_matter (
    matter_id BIGINT NOT NULL AUTO_INCREMENT,
    jurisdiction_id BIGINT NULL,
    matter_number VARCHAR(100) NOT NULL,
    title VARCHAR(300) NOT NULL,
    matter_type VARCHAR(40) NOT NULL,
    status VARCHAR(30) NOT NULL,
    owner_user_id BIGINT NOT NULL,
    confidentiality_classification VARCHAR(30) NOT NULL,
    opened_on DATE NOT NULL,
    closed_on DATE NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_legal_matter PRIMARY KEY (matter_id),
    CONSTRAINT uq_legal_matter_matter_number UNIQUE (matter_number),
    CONSTRAINT chk_legal_matter_type
        CHECK (matter_type IN ('LITIGATION', 'OPPOSITION', 'PARAGRAPH_IV', 'OFFICE_ACTION', 'OTHER')),
    CONSTRAINT chk_legal_matter_status CHECK (status IN ('OPEN', 'ON_HOLD', 'CLOSED')),
    CONSTRAINT fk_legal_matter_jurisdiction FOREIGN KEY (jurisdiction_id)
        REFERENCES jurisdiction (jurisdiction_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_legal_matter_owner_user FOREIGN KEY (owner_user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_legal_matter_status_opened (status, opened_on),
    INDEX ix_legal_matter_owner_status (owner_user_id, status),
    INDEX ix_legal_matter_jurisdiction_type (jurisdiction_id, matter_type)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE user_role_assignment
    ADD CONSTRAINT fk_user_role_assignment_matter FOREIGN KEY (matter_id)
        REFERENCES legal_matter (matter_id) ON DELETE RESTRICT ON UPDATE RESTRICT;

CREATE TABLE matter_product (
    matter_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    relationship_note TEXT NULL,
    added_by_user_id BIGINT NULL,
    added_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_matter_product PRIMARY KEY (matter_id, product_id),
    CONSTRAINT fk_matter_product_matter FOREIGN KEY (matter_id)
        REFERENCES legal_matter (matter_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_matter_product_product FOREIGN KEY (product_id)
        REFERENCES product (product_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_matter_product_added_by_user FOREIGN KEY (added_by_user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_matter_product_product_id (product_id),
    INDEX ix_matter_product_added_by_user_id (added_by_user_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE matter_patent (
    matter_id BIGINT NOT NULL,
    patent_id BIGINT NOT NULL,
    relationship_note TEXT NULL,
    added_by_user_id BIGINT NULL,
    added_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_matter_patent PRIMARY KEY (matter_id, patent_id),
    CONSTRAINT fk_matter_patent_matter FOREIGN KEY (matter_id)
        REFERENCES legal_matter (matter_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_matter_patent_patent FOREIGN KEY (patent_id)
        REFERENCES patent_record (patent_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_matter_patent_added_by_user FOREIGN KEY (added_by_user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_matter_patent_patent_id (patent_id),
    INDEX ix_matter_patent_added_by_user_id (added_by_user_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE matter_protection (
    matter_id BIGINT NOT NULL,
    protection_record_id BIGINT NOT NULL,
    relationship_note TEXT NULL,
    added_by_user_id BIGINT NULL,
    added_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_matter_protection PRIMARY KEY (matter_id, protection_record_id),
    CONSTRAINT fk_matter_protection_matter FOREIGN KEY (matter_id)
        REFERENCES legal_matter (matter_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_matter_protection_protection_record FOREIGN KEY (protection_record_id)
        REFERENCES protection_record (protection_record_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_matter_protection_added_by_user FOREIGN KEY (added_by_user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_matter_protection_protection_record_id (protection_record_id),
    INDEX ix_matter_protection_added_by_user_id (added_by_user_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE matter_participant (
    matter_participant_id BIGINT NOT NULL AUTO_INCREMENT,
    matter_id BIGINT NOT NULL,
    user_id BIGINT NULL,
    firm_id BIGINT NULL,
    participant_role VARCHAR(40) NOT NULL,
    valid_from DATE NOT NULL,
    valid_to DATE NULL,
    is_lead BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_matter_participant PRIMARY KEY (matter_participant_id),
    CONSTRAINT chk_matter_participant_exactly_one_party
        CHECK ((user_id IS NOT NULL AND firm_id IS NULL) OR (user_id IS NULL AND firm_id IS NOT NULL)),
    CONSTRAINT chk_matter_participant_valid_dates
        CHECK (valid_to IS NULL OR valid_to >= valid_from),
    CONSTRAINT fk_matter_participant_matter FOREIGN KEY (matter_id)
        REFERENCES legal_matter (matter_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_matter_participant_user FOREIGN KEY (user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_matter_participant_firm FOREIGN KEY (firm_id)
        REFERENCES counsel_firm (counsel_firm_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_matter_participant_matter_valid_to (matter_id, valid_to),
    INDEX ix_matter_participant_user_id (user_id),
    INDEX ix_matter_participant_firm_id (firm_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE task (
    task_id BIGINT NOT NULL AUTO_INCREMENT,
    matter_id BIGINT NULL,
    patent_id BIGINT NULL,
    protection_record_id BIGINT NULL,
    title VARCHAR(250) NOT NULL,
    description TEXT NULL,
    status VARCHAR(20) NOT NULL,
    priority VARCHAR(20) NOT NULL,
    created_by_user_id BIGINT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    completed_at TIMESTAMP(6) NULL,
    CONSTRAINT pk_task PRIMARY KEY (task_id),
    CONSTRAINT chk_task_context CHECK (matter_id IS NOT NULL OR patent_id IS NOT NULL OR protection_record_id IS NOT NULL),
    CONSTRAINT chk_task_status CHECK (status IN ('OPEN', 'IN_PROGRESS', 'BLOCKED', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT chk_task_priority CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH')),
    CONSTRAINT fk_task_matter FOREIGN KEY (matter_id)
        REFERENCES legal_matter (matter_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_task_patent FOREIGN KEY (patent_id)
        REFERENCES patent_record (patent_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_task_protection_record FOREIGN KEY (protection_record_id)
        REFERENCES protection_record (protection_record_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_task_created_by_user FOREIGN KEY (created_by_user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_task_matter_status (matter_id, status),
    INDEX ix_task_patent_status (patent_id, status),
    INDEX ix_task_protection_record_status (protection_record_id, status),
    INDEX ix_task_created_by_user_id (created_by_user_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE task_assignee (
    task_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    assigned_by_user_id BIGINT NULL,
    assigned_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    assignment_status VARCHAR(20) NOT NULL,
    CONSTRAINT pk_task_assignee PRIMARY KEY (task_id, user_id),
    CONSTRAINT chk_task_assignee_status CHECK (assignment_status IN ('ACTIVE', 'REMOVED')),
    CONSTRAINT fk_task_assignee_task FOREIGN KEY (task_id)
        REFERENCES task (task_id) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT fk_task_assignee_user FOREIGN KEY (user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_task_assignee_assigned_by_user FOREIGN KEY (assigned_by_user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_task_assignee_user_id (user_id),
    INDEX ix_task_assignee_assigned_by_user_id (assigned_by_user_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE document (
    document_id BIGINT NOT NULL AUTO_INCREMENT,
    title VARCHAR(300) NOT NULL,
    document_type VARCHAR(40) NOT NULL,
    confidentiality_classification VARCHAR(30) NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_by_user_id BIGINT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_document PRIMARY KEY (document_id),
    CONSTRAINT fk_document_created_by_user FOREIGN KEY (created_by_user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_document_status_classification (status, confidentiality_classification),
    INDEX ix_document_created_by_user_id (created_by_user_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE document_version (
    document_version_id BIGINT NOT NULL AUTO_INCREMENT,
    document_id BIGINT NOT NULL,
    version_number INT NOT NULL,
    storage_path VARCHAR(1000) NOT NULL,
    filename VARCHAR(500) NOT NULL,
    media_type VARCHAR(150) NOT NULL,
    size_bytes BIGINT NOT NULL,
    sha256 CHAR(64) NOT NULL,
    uploaded_by_user_id BIGINT NOT NULL,
    uploaded_at TIMESTAMP(6) NOT NULL,
    source_reference_id BIGINT NULL,
    supersedes_version_id BIGINT NULL,
    note TEXT NULL,
    CONSTRAINT pk_document_version PRIMARY KEY (document_version_id),
    CONSTRAINT uq_document_version_number UNIQUE (document_id, version_number),
    CONSTRAINT chk_document_version_values CHECK (version_number > 0 AND size_bytes >= 0),
    CONSTRAINT fk_document_version_document FOREIGN KEY (document_id)
        REFERENCES document (document_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_document_version_uploaded_by_user FOREIGN KEY (uploaded_by_user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_document_version_source_reference FOREIGN KEY (source_reference_id)
        REFERENCES source_reference (source_reference_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_document_version_supersedes FOREIGN KEY (supersedes_version_id)
        REFERENCES document_version (document_version_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_document_version_sha256 (sha256),
    INDEX ix_document_version_uploaded_by_user_time (uploaded_by_user_id, uploaded_at),
    INDEX ix_document_version_source_reference_id (source_reference_id),
    INDEX ix_document_version_supersedes (supersedes_version_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE matter_event (
    matter_event_id BIGINT NOT NULL AUTO_INCREMENT,
    matter_id BIGINT NOT NULL,
    event_type VARCHAR(40) NOT NULL,
    occurred_at TIMESTAMP(6) NOT NULL,
    recorded_at TIMESTAMP(6) NOT NULL,
    summary VARCHAR(500) NOT NULL,
    notes TEXT NULL,
    source_reference_id BIGINT NULL,
    recorded_by_user_id BIGINT NOT NULL,
    document_version_id BIGINT NULL,
    confidentiality_classification VARCHAR(30) NOT NULL,
    CONSTRAINT pk_matter_event PRIMARY KEY (matter_event_id),
    CONSTRAINT fk_matter_event_matter FOREIGN KEY (matter_id)
        REFERENCES legal_matter (matter_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_matter_event_source_reference FOREIGN KEY (source_reference_id)
        REFERENCES source_reference (source_reference_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_matter_event_recorded_by_user FOREIGN KEY (recorded_by_user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_matter_event_document_version FOREIGN KEY (document_version_id)
        REFERENCES document_version (document_version_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_matter_event_matter_occurred (matter_id, occurred_at),
    INDEX ix_matter_event_source_reference_id (source_reference_id),
    INDEX ix_matter_event_recorded_by_user_id (recorded_by_user_id),
    INDEX ix_matter_event_document_version_id (document_version_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE deadline (
    deadline_id BIGINT NOT NULL AUTO_INCREMENT,
    task_id BIGINT NULL,
    matter_id BIGINT NULL,
    patent_id BIGINT NULL,
    protection_record_id BIGINT NULL,
    deadline_kind VARCHAR(40) NOT NULL,
    origin VARCHAR(20) NOT NULL,
    due_date DATE NOT NULL,
    due_time TIME NULL,
    timezone VARCHAR(100) NULL,
    status VARCHAR(20) NOT NULL,
    source_reference_id BIGINT NULL,
    verification_state VARCHAR(20) NOT NULL,
    recorded_by_user_id BIGINT NOT NULL,
    verified_by_user_id BIGINT NULL,
    superseded_deadline_id BIGINT NULL,
    reason VARCHAR(1000) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_deadline PRIMARY KEY (deadline_id),
    CONSTRAINT uq_deadline_superseded_deadline UNIQUE (superseded_deadline_id),
    CONSTRAINT chk_deadline_context
        CHECK (task_id IS NOT NULL OR matter_id IS NOT NULL OR patent_id IS NOT NULL OR protection_record_id IS NOT NULL),
    CONSTRAINT chk_deadline_status CHECK (status IN ('OPEN', 'COMPLETED', 'SUPERSEDED', 'CANCELLED')),
    CONSTRAINT chk_deadline_origin CHECK (origin IN ('INTERNAL', 'EXTERNAL')),
    CONSTRAINT chk_deadline_verification_state
        CHECK (verification_state IN ('UNVERIFIED', 'PENDING_REVIEW', 'VERIFIED', 'REJECTED')),
    CONSTRAINT fk_deadline_task FOREIGN KEY (task_id)
        REFERENCES task (task_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_deadline_matter FOREIGN KEY (matter_id)
        REFERENCES legal_matter (matter_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_deadline_patent FOREIGN KEY (patent_id)
        REFERENCES patent_record (patent_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_deadline_protection_record FOREIGN KEY (protection_record_id)
        REFERENCES protection_record (protection_record_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_deadline_source_reference FOREIGN KEY (source_reference_id)
        REFERENCES source_reference (source_reference_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_deadline_recorded_by_user FOREIGN KEY (recorded_by_user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_deadline_verified_by_user FOREIGN KEY (verified_by_user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_deadline_superseded_deadline FOREIGN KEY (superseded_deadline_id)
        REFERENCES deadline (deadline_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_deadline_task_status (task_id, status),
    INDEX ix_deadline_matter_due_date (matter_id, due_date),
    INDEX ix_deadline_patent_due_date (patent_id, due_date),
    INDEX ix_deadline_protection_record_due_date (protection_record_id, due_date),
    INDEX ix_deadline_source_reference_id (source_reference_id),
    INDEX ix_deadline_recorded_by_user_id (recorded_by_user_id),
    INDEX ix_deadline_verified_by_user_id (verified_by_user_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE matter_document (
    matter_id BIGINT NOT NULL,
    document_id BIGINT NOT NULL,
    link_type VARCHAR(40) NOT NULL,
    linked_by_user_id BIGINT NOT NULL,
    linked_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_matter_document PRIMARY KEY (matter_id, document_id),
    CONSTRAINT fk_matter_document_matter FOREIGN KEY (matter_id)
        REFERENCES legal_matter (matter_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_matter_document_document FOREIGN KEY (document_id)
        REFERENCES document (document_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_matter_document_linked_by_user FOREIGN KEY (linked_by_user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_matter_document_document_id (document_id),
    INDEX ix_matter_document_linked_by_user_id (linked_by_user_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE patent_document (
    patent_id BIGINT NOT NULL,
    document_id BIGINT NOT NULL,
    link_type VARCHAR(40) NOT NULL,
    linked_by_user_id BIGINT NOT NULL,
    linked_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_patent_document PRIMARY KEY (patent_id, document_id),
    CONSTRAINT fk_patent_document_patent FOREIGN KEY (patent_id)
        REFERENCES patent_record (patent_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_patent_document_document FOREIGN KEY (document_id)
        REFERENCES document (document_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_patent_document_linked_by_user FOREIGN KEY (linked_by_user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_patent_document_document_id (document_id),
    INDEX ix_patent_document_linked_by_user_id (linked_by_user_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE protection_document (
    protection_record_id BIGINT NOT NULL,
    document_id BIGINT NOT NULL,
    link_type VARCHAR(40) NOT NULL,
    linked_by_user_id BIGINT NOT NULL,
    linked_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_protection_document PRIMARY KEY (protection_record_id, document_id),
    CONSTRAINT fk_protection_document_protection_record FOREIGN KEY (protection_record_id)
        REFERENCES protection_record (protection_record_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_protection_document_document FOREIGN KEY (document_id)
        REFERENCES document (document_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_protection_document_linked_by_user FOREIGN KEY (linked_by_user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_protection_document_document_id (document_id),
    INDEX ix_protection_document_linked_by_user_id (linked_by_user_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
