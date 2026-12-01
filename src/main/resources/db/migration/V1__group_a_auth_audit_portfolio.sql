CREATE TABLE app_user (
    user_id BIGINT NOT NULL AUTO_INCREMENT,
    email VARCHAR(320) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    display_name VARCHAR(200) NOT NULL,
    account_status VARCHAR(20) NOT NULL,
    identity_issuer VARCHAR(255) NULL,
    identity_subject VARCHAR(255) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6),
    last_login_at TIMESTAMP(6) NULL,
    CONSTRAINT pk_app_user PRIMARY KEY (user_id),
    CONSTRAINT uq_app_user_email UNIQUE (email),
    CONSTRAINT uq_app_user_identity UNIQUE (identity_issuer, identity_subject),
    CONSTRAINT chk_app_user_account_status
        CHECK (account_status IN ('ACTIVE', 'DISABLED', 'INVITED')),
    INDEX ix_app_user_account_status (account_status)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE role (
    role_id BIGINT NOT NULL AUTO_INCREMENT,
    role_key VARCHAR(40) NOT NULL,
    display_name VARCHAR(100) NOT NULL,
    description VARCHAR(500) NOT NULL,
    CONSTRAINT pk_role PRIMARY KEY (role_id),
    CONSTRAINT uq_role_role_key UNIQUE (role_key)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE permission (
    permission_id BIGINT NOT NULL AUTO_INCREMENT,
    permission_key VARCHAR(40) NOT NULL,
    description VARCHAR(300) NOT NULL,
    CONSTRAINT pk_permission PRIMARY KEY (permission_id),
    CONSTRAINT uq_permission_permission_key UNIQUE (permission_key)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE role_permission (
    role_id BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    CONSTRAINT pk_role_permission PRIMARY KEY (role_id, permission_id),
    CONSTRAINT fk_role_permission_role
        FOREIGN KEY (role_id) REFERENCES role (role_id)
        ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT fk_role_permission_permission
        FOREIGN KEY (permission_id) REFERENCES permission (permission_id)
        ON DELETE CASCADE ON UPDATE RESTRICT,
    INDEX ix_role_permission_permission_id (permission_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE audit_event (
    audit_event_id BIGINT NOT NULL AUTO_INCREMENT,
    actor_user_id BIGINT NULL,
    entity_type VARCHAR(80) NOT NULL,
    entity_id BIGINT NOT NULL,
    action VARCHAR(80) NOT NULL,
    occurred_at TIMESTAMP(6) NOT NULL,
    before_json JSON NULL,
    after_json JSON NULL,
    reason VARCHAR(1000) NULL,
    CONSTRAINT pk_audit_event PRIMARY KEY (audit_event_id),
    CONSTRAINT fk_audit_event_actor
        FOREIGN KEY (actor_user_id) REFERENCES app_user (user_id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_audit_event_entity (entity_type, entity_id),
    INDEX ix_audit_event_actor_time (actor_user_id, occurred_at),
    INDEX ix_audit_event_occurred_at (occurred_at)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE portfolio (
    portfolio_id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(200) NOT NULL,
    description TEXT NULL,
    status VARCHAR(20) NOT NULL,
    created_by_user_id BIGINT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_portfolio PRIMARY KEY (portfolio_id),
    CONSTRAINT uq_portfolio_name UNIQUE (name),
    CONSTRAINT chk_portfolio_status
        CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    CONSTRAINT fk_portfolio_created_by_user
        FOREIGN KEY (created_by_user_id) REFERENCES app_user (user_id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_portfolio_status (status),
    INDEX ix_portfolio_created_by_user (created_by_user_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE user_role_assignment (
    assignment_id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    portfolio_id BIGINT NULL,
    matter_id BIGINT NULL,
    scope_type VARCHAR(20) NOT NULL,
    granted_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    expires_at TIMESTAMP(6) NULL,
    granted_by_user_id BIGINT NOT NULL,
    CONSTRAINT pk_user_role_assignment PRIMARY KEY (assignment_id),
    CONSTRAINT fk_user_role_assignment_user
        FOREIGN KEY (user_id) REFERENCES app_user (user_id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_user_role_assignment_role
        FOREIGN KEY (role_id) REFERENCES role (role_id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_user_role_assignment_portfolio
        FOREIGN KEY (portfolio_id) REFERENCES portfolio (portfolio_id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_user_role_assignment_grantor
        FOREIGN KEY (granted_by_user_id) REFERENCES app_user (user_id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_user_role_assignment_scope
        CHECK (
            (scope_type = 'GLOBAL' AND portfolio_id IS NULL AND matter_id IS NULL)
            OR
            (scope_type = 'PORTFOLIO' AND portfolio_id IS NOT NULL AND matter_id IS NULL)
            OR
            (scope_type = 'MATTER' AND portfolio_id IS NULL AND matter_id IS NOT NULL)
        ),
    INDEX ix_user_role_assignment_user_scope (user_id, scope_type),
    INDEX ix_user_role_assignment_role (role_id),
    INDEX ix_user_role_assignment_portfolio (portfolio_id),
    INDEX ix_user_role_assignment_matter (matter_id),
    INDEX ix_user_role_assignment_grantor (granted_by_user_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO role (role_key, display_name, description) VALUES
    ('ADMIN', 'Administrator', 'Manages users, roles, and installation settings.'),
    ('IP_MANAGER', 'IP Manager', 'Manages granted portfolio and matter scope.'),
    ('IP_ANALYST', 'IP Analyst', 'Maintains records and submits verification recommendations.'),
    ('LEGAL_REVIEWER', 'Legal Reviewer', 'Reviews legal records and assigned approvals.'),
    ('COUNSEL', 'External Counsel', 'Works within explicitly granted matters.'),
    ('EXEC_VIEWER', 'Executive Viewer', 'Reads global aggregate and read-only views.');

INSERT INTO permission (permission_key, description) VALUES
    ('READ', 'Read authorized records.'),
    ('CREATE_EDIT', 'Create and edit records within authorized scope.'),
    ('VERIFY', 'Verify records within authorized scope.'),
    ('APPROVE', 'Act on assigned approvals.'),
    ('EXPORT', 'Export records within authorized scope.'),
    ('ADMINISTER', 'Administer users, roles, and installation settings.');

INSERT INTO role_permission (role_id, permission_id)
SELECT r.role_id, p.permission_id
FROM role r
JOIN permission p
WHERE
    (r.role_key = 'ADMIN'
        AND p.permission_key IN ('READ', 'CREATE_EDIT', 'EXPORT', 'ADMINISTER'))
    OR
    (r.role_key = 'IP_MANAGER'
        AND p.permission_key IN ('READ', 'CREATE_EDIT', 'VERIFY', 'APPROVE', 'EXPORT'))
    OR
    (r.role_key = 'IP_ANALYST'
        AND p.permission_key IN ('READ', 'CREATE_EDIT', 'EXPORT'))
    OR
    (r.role_key = 'LEGAL_REVIEWER'
        AND p.permission_key IN ('READ', 'CREATE_EDIT', 'VERIFY', 'APPROVE', 'EXPORT'))
    OR
    (r.role_key = 'COUNSEL'
        AND p.permission_key IN ('READ', 'CREATE_EDIT', 'EXPORT'))
    OR
    (r.role_key = 'EXEC_VIEWER'
        AND p.permission_key = 'READ');
