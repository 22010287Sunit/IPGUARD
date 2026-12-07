CREATE TABLE protection_type (
    protection_type_id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(50) NOT NULL,
    label VARCHAR(120) NOT NULL,
    mechanism_class VARCHAR(30) NOT NULL,
    description VARCHAR(500) NOT NULL,
    active BOOLEAN NOT NULL,
    CONSTRAINT pk_protection_type PRIMARY KEY (protection_type_id),
    CONSTRAINT uq_protection_type_code UNIQUE (code)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO protection_type (code, label, mechanism_class, description, active) VALUES
    ('US_REGULATORY_EXCLUSIVITY', 'US regulatory exclusivity', 'REGULATORY',
        'Illustrative category only; no duration or legal rule is implied.', TRUE),
    ('PATENT_TERM_REFERENCE', 'Patent term reference', 'PATENT_TERM',
        'Timeline reference label only; not a regulatory protection record.', TRUE);

CREATE TABLE protection_record (
    protection_record_id BIGINT NOT NULL AUTO_INCREMENT,
    jurisdiction_id BIGINT NOT NULL,
    protection_type_id BIGINT NOT NULL,
    external_identifier VARCHAR(200) NULL,
    title VARCHAR(500) NULL,
    authority VARCHAR(200) NULL,
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_protection_record PRIMARY KEY (protection_record_id),
    CONSTRAINT fk_protection_record_jurisdiction FOREIGN KEY (jurisdiction_id)
        REFERENCES jurisdiction (jurisdiction_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_protection_record_type FOREIGN KEY (protection_type_id)
        REFERENCES protection_type (protection_type_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_protection_record_jurisdiction_type (jurisdiction_id, protection_type_id),
    INDEX ix_protection_record_external_identifier (external_identifier)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE protection_product (
    protection_record_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    association_basis VARCHAR(40) NOT NULL,
    source_reference_id BIGINT NULL,
    review_state VARCHAR(20) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_protection_product PRIMARY KEY (protection_record_id, product_id),
    CONSTRAINT fk_protection_product_record FOREIGN KEY (protection_record_id)
        REFERENCES protection_record (protection_record_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_protection_product_product FOREIGN KEY (product_id)
        REFERENCES product (product_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_protection_product_source_reference FOREIGN KEY (source_reference_id)
        REFERENCES source_reference (source_reference_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_protection_product_product_id (product_id),
    INDEX ix_protection_product_source_reference_id (source_reference_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE protection_observation (
    protection_observation_id BIGINT NOT NULL AUTO_INCREMENT,
    protection_record_id BIGINT NOT NULL,
    reported_status VARCHAR(100) NOT NULL,
    start_date DATE NULL,
    end_date DATE NULL,
    date_semantics VARCHAR(40) NULL,
    source_reference_id BIGINT NULL,
    observed_at TIMESTAMP(6) NOT NULL,
    recorded_at TIMESTAMP(6) NOT NULL,
    recorded_by_user_id BIGINT NOT NULL,
    verification_state VARCHAR(20) NOT NULL,
    verified_by_user_id BIGINT NULL,
    verified_at TIMESTAMP(6) NULL,
    supersedes_observation_id BIGINT NULL,
    correction_reason VARCHAR(1000) NULL,
    CONSTRAINT pk_protection_observation PRIMARY KEY (protection_observation_id),
    CONSTRAINT fk_protection_observation_record FOREIGN KEY (protection_record_id)
        REFERENCES protection_record (protection_record_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_protection_observation_source_reference FOREIGN KEY (source_reference_id)
        REFERENCES source_reference (source_reference_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_protection_observation_recorded_by FOREIGN KEY (recorded_by_user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_protection_observation_verified_by FOREIGN KEY (verified_by_user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_protection_observation_supersedes FOREIGN KEY (supersedes_observation_id)
        REFERENCES protection_observation (protection_observation_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_protection_observation_verification
        CHECK (verification_state IN ('UNVERIFIED', 'PENDING_REVIEW', 'VERIFIED', 'REJECTED')),
    CONSTRAINT uq_protection_observation_supersedes UNIQUE (supersedes_observation_id),
    INDEX ix_protection_observation_record_verification_observed
        (protection_record_id, verification_state, observed_at),
    INDEX ix_protection_observation_source_reference (source_reference_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
