CREATE TABLE product (
    product_id BIGINT NOT NULL AUTO_INCREMENT,
    product_code VARCHAR(100) NOT NULL,
    name VARCHAR(250) NOT NULL,
    ingredient VARCHAR(250) NULL,
    strength VARCHAR(100) NULL,
    dosage_form VARCHAR(100) NULL,
    route VARCHAR(100) NULL,
    development_code VARCHAR(100) NULL,
    status VARCHAR(20) NOT NULL,
    created_by_user_id BIGINT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_product PRIMARY KEY (product_id),
    CONSTRAINT uq_product_product_code UNIQUE (product_code),
    CONSTRAINT chk_product_status CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    CONSTRAINT fk_product_created_by_user FOREIGN KEY (created_by_user_id) REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_product_name (name)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE jurisdiction (
    jurisdiction_id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(20) NOT NULL,
    name VARCHAR(150) NOT NULL,
    active BOOLEAN NOT NULL,
    CONSTRAINT pk_jurisdiction PRIMARY KEY (jurisdiction_id),
    CONSTRAINT uq_jurisdiction_code UNIQUE (code)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE data_provider (
    data_provider_id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(200) NOT NULL,
    provider_type VARCHAR(40) NOT NULL,
    active BOOLEAN NOT NULL,
    terms_reference VARCHAR(1000) NULL,
    CONSTRAINT pk_data_provider PRIMARY KEY (data_provider_id),
    CONSTRAINT uq_data_provider_name_type UNIQUE (name, provider_type),
    INDEX ix_data_provider_active (active)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE source_reference (
    source_reference_id BIGINT NOT NULL AUTO_INCREMENT,
    data_provider_id BIGINT NULL,
    source_name VARCHAR(250) NOT NULL,
    source_type VARCHAR(40) NOT NULL,
    uri VARCHAR(2000) NULL,
    reference_identifier VARCHAR(300) NULL,
    retrieved_at TIMESTAMP(6) NULL,
    effective_date DATE NULL,
    citation VARCHAR(1000) NULL,
    content_hash CHAR(64) NULL,
    notes TEXT NULL,
    CONSTRAINT pk_source_reference PRIMARY KEY (source_reference_id),
    CONSTRAINT fk_source_reference_data_provider FOREIGN KEY (data_provider_id) REFERENCES data_provider (data_provider_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_source_reference_data_provider (data_provider_id),
    INDEX ix_source_reference_source_type (source_type),
    INDEX ix_source_reference_retrieved_at (retrieved_at)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE standard_status_code (
    standard_status_code_id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(40) NOT NULL,
    label VARCHAR(100) NOT NULL,
    description VARCHAR(500) NOT NULL,
    active BOOLEAN NOT NULL,
    CONSTRAINT pk_standard_status_code PRIMARY KEY (standard_status_code_id),
    CONSTRAINT uq_standard_status_code_code UNIQUE (code)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO jurisdiction (code, name, active) VALUES ('US', 'United States', TRUE);
INSERT INTO standard_status_code (code, label, description, active) VALUES
 ('PENDING', 'Pending', 'Pending status observation.', TRUE),
 ('GRANTED', 'Granted', 'Patent granted.', TRUE),
 ('ABANDONED', 'Abandoned', 'Application abandoned.', TRUE),
 ('EXPIRED', 'Expired', 'Patent expired.', TRUE),
 ('WITHDRAWN', 'Withdrawn', 'Application withdrawn.', TRUE),
 ('UNKNOWN', 'Unknown', 'Status is unknown.', TRUE);

CREATE TABLE patent_record (
    patent_id BIGINT NOT NULL AUTO_INCREMENT,
    jurisdiction_id BIGINT NOT NULL,
    record_kind VARCHAR(20) NOT NULL,
    normalized_identifier VARCHAR(160) NOT NULL,
    identifier_display VARCHAR(200) NOT NULL,
    title VARCHAR(1000) NULL,
    applicant VARCHAR(500) NULL,
    owner VARCHAR(500) NULL,
    filing_date DATE NULL,
    publication_date DATE NULL,
    grant_date DATE NULL,
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    created_by_user_id BIGINT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_patent_record PRIMARY KEY (patent_id),
    CONSTRAINT fk_patent_record_jurisdiction FOREIGN KEY (jurisdiction_id) REFERENCES jurisdiction (jurisdiction_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_patent_record_created_by_user FOREIGN KEY (created_by_user_id) REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT uq_patent_record_identity UNIQUE (jurisdiction_id, normalized_identifier, record_kind),
    CONSTRAINT chk_patent_record_kind CHECK (record_kind IN ('APPLICATION', 'GRANT')),
    INDEX ix_patent_record_normalized_identifier (normalized_identifier),
    INDEX ix_patent_record_jurisdiction_kind (jurisdiction_id, record_kind),
    INDEX ix_patent_record_title (title(200))
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE portfolio_product (
    portfolio_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    added_by_user_id BIGINT NULL,
    added_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_portfolio_product PRIMARY KEY (portfolio_id, product_id),
    CONSTRAINT fk_portfolio_product_portfolio FOREIGN KEY (portfolio_id) REFERENCES portfolio (portfolio_id) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT fk_portfolio_product_product FOREIGN KEY (product_id) REFERENCES product (product_id) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT fk_portfolio_product_added_by_user FOREIGN KEY (added_by_user_id) REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_portfolio_product_product_id (product_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE portfolio_patent (
    portfolio_id BIGINT NOT NULL,
    patent_id BIGINT NOT NULL,
    added_by_user_id BIGINT NULL,
    added_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_portfolio_patent PRIMARY KEY (portfolio_id, patent_id),
    CONSTRAINT fk_portfolio_patent_portfolio FOREIGN KEY (portfolio_id) REFERENCES portfolio (portfolio_id) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT fk_portfolio_patent_patent FOREIGN KEY (patent_id) REFERENCES patent_record (patent_id) ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT fk_portfolio_patent_added_by_user FOREIGN KEY (added_by_user_id) REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_portfolio_patent_patent_id (patent_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE product_patent (
    product_patent_id BIGINT NOT NULL AUTO_INCREMENT,
    product_id BIGINT NOT NULL,
    patent_id BIGINT NOT NULL,
    source_reference_id BIGINT NULL,
    created_by_user_id BIGINT NOT NULL,
    association_type VARCHAR(40) NOT NULL,
    rationale TEXT NULL,
    review_state VARCHAR(20) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_product_patent PRIMARY KEY (product_patent_id),
    CONSTRAINT fk_product_patent_product FOREIGN KEY (product_id) REFERENCES product (product_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_product_patent_patent FOREIGN KEY (patent_id) REFERENCES patent_record (patent_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_product_patent_source_reference FOREIGN KEY (source_reference_id) REFERENCES source_reference (source_reference_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_product_patent_created_by_user FOREIGN KEY (created_by_user_id) REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT uq_product_patent_association UNIQUE (product_id, patent_id, association_type),
    INDEX ix_product_patent_patent_id (patent_id),
    INDEX ix_product_patent_source_reference_id (source_reference_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE patent_family (
    patent_family_id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(200) NOT NULL,
    description TEXT NULL,
    created_by_user_id BIGINT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_patent_family PRIMARY KEY (patent_family_id),
    CONSTRAINT uq_patent_family_name UNIQUE (name),
    CONSTRAINT fk_patent_family_created_by_user FOREIGN KEY (created_by_user_id) REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE patent_family_member (
    family_id BIGINT NOT NULL,
    patent_id BIGINT NOT NULL,
    membership_basis VARCHAR(40) NOT NULL,
    review_state VARCHAR(20) NOT NULL,
    source_reference_id BIGINT NULL,
    added_by_user_id BIGINT NOT NULL,
    added_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_patent_family_member PRIMARY KEY (family_id, patent_id),
    CONSTRAINT fk_patent_family_member_family FOREIGN KEY (family_id) REFERENCES patent_family (patent_family_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_patent_family_member_patent FOREIGN KEY (patent_id) REFERENCES patent_record (patent_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_patent_family_member_source_reference FOREIGN KEY (source_reference_id) REFERENCES source_reference (source_reference_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_patent_family_member_added_by_user FOREIGN KEY (added_by_user_id) REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_patent_family_member_patent_id (patent_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE patent_relationship (
    patent_relationship_id BIGINT NOT NULL AUTO_INCREMENT,
    from_patent_id BIGINT NOT NULL,
    to_patent_id BIGINT NOT NULL,
    relationship_type VARCHAR(40) NOT NULL,
    review_state VARCHAR(20) NOT NULL,
    source_reference_id BIGINT NULL,
    effective_date DATE NULL,
    created_by_user_id BIGINT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_patent_relationship PRIMARY KEY (patent_relationship_id),
    CONSTRAINT fk_patent_relationship_from_patent FOREIGN KEY (from_patent_id) REFERENCES patent_record (patent_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_patent_relationship_to_patent FOREIGN KEY (to_patent_id) REFERENCES patent_record (patent_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_patent_relationship_source_reference FOREIGN KEY (source_reference_id) REFERENCES source_reference (source_reference_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_patent_relationship_created_by_user FOREIGN KEY (created_by_user_id) REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_patent_relationship_distinct_patents CHECK (from_patent_id <> to_patent_id),
    CONSTRAINT uq_patent_relationship_identity UNIQUE (from_patent_id, to_patent_id, relationship_type),
    INDEX ix_patent_relationship_to_patent_id (to_patent_id),
    INDEX ix_patent_relationship_type_review_state (relationship_type, review_state)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE patent_status_observation (
    status_observation_id BIGINT NOT NULL AUTO_INCREMENT,
    patent_id BIGINT NOT NULL,
    standard_status_code_id BIGINT NULL,
    source_reference_id BIGINT NULL,
    raw_status VARCHAR(300) NOT NULL,
    status_effective_date DATE NULL,
    observed_at TIMESTAMP(6) NOT NULL,
    recorded_at TIMESTAMP(6) NOT NULL,
    recorded_by_user_id BIGINT NOT NULL,
    verification_state VARCHAR(20) NOT NULL,
    verified_by_user_id BIGINT NULL,
    verified_at TIMESTAMP(6) NULL,
    supersedes_observation_id BIGINT NULL,
    correction_reason VARCHAR(1000) NULL,
    notes TEXT NULL,
    CONSTRAINT pk_patent_status_observation PRIMARY KEY (status_observation_id),
    CONSTRAINT fk_patent_status_observation_patent FOREIGN KEY (patent_id) REFERENCES patent_record (patent_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_patent_status_observation_status_code FOREIGN KEY (standard_status_code_id) REFERENCES standard_status_code (standard_status_code_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_patent_status_observation_source_reference FOREIGN KEY (source_reference_id) REFERENCES source_reference (source_reference_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_patent_status_observation_recorded_by FOREIGN KEY (recorded_by_user_id) REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_patent_status_observation_verified_by FOREIGN KEY (verified_by_user_id) REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_patent_status_observation_supersedes FOREIGN KEY (supersedes_observation_id) REFERENCES patent_status_observation (status_observation_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_patent_status_observation_verification CHECK (verification_state IN ('UNVERIFIED', 'PENDING_REVIEW', 'VERIFIED', 'REJECTED')),
    CONSTRAINT uq_patent_status_observation_supersedes UNIQUE (supersedes_observation_id),
    INDEX ix_patent_status_observation_patent_verification_observed (patent_id, verification_state, observed_at),
    INDEX ix_patent_status_observation_source_reference (source_reference_id),
    INDEX ix_patent_status_observation_supersedes (supersedes_observation_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE patent_term_observation (
    patent_term_observation_id BIGINT NOT NULL AUTO_INCREMENT,
    patent_id BIGINT NOT NULL,
    date_kind VARCHAR(30) NOT NULL,
    date_value DATE NOT NULL,
    calculation_kind VARCHAR(30) NOT NULL,
    rule_version VARCHAR(100) NULL,
    source_reference_id BIGINT NULL,
    recorded_by_user_id BIGINT NOT NULL,
    recorded_at TIMESTAMP(6) NOT NULL,
    verification_state VARCHAR(20) NOT NULL,
    verified_by_user_id BIGINT NULL,
    verified_at TIMESTAMP(6) NULL,
    supersedes_observation_id BIGINT NULL,
    correction_reason VARCHAR(1000) NULL,
    CONSTRAINT pk_patent_term_observation PRIMARY KEY (patent_term_observation_id),
    CONSTRAINT fk_patent_term_observation_patent FOREIGN KEY (patent_id) REFERENCES patent_record (patent_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_patent_term_observation_source_reference FOREIGN KEY (source_reference_id) REFERENCES source_reference (source_reference_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_patent_term_observation_recorded_by FOREIGN KEY (recorded_by_user_id) REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_patent_term_observation_verified_by FOREIGN KEY (verified_by_user_id) REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_patent_term_observation_supersedes FOREIGN KEY (supersedes_observation_id) REFERENCES patent_term_observation (patent_term_observation_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_patent_term_observation_verification CHECK (verification_state IN ('UNVERIFIED', 'PENDING_REVIEW', 'VERIFIED', 'REJECTED')),
    CONSTRAINT uq_patent_term_observation_supersedes UNIQUE (supersedes_observation_id),
    INDEX ix_patent_term_observation_patent_kind_recorded (patent_id, date_kind, recorded_at),
    INDEX ix_patent_term_observation_source_reference (source_reference_id),
    INDEX ix_patent_term_observation_supersedes (supersedes_observation_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
