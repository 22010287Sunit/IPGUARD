CREATE TABLE approval_request (
    approval_request_id BIGINT NOT NULL AUTO_INCREMENT,
    matter_id BIGINT NULL,
    task_id BIGINT NULL,
    patent_status_observation_id BIGINT NULL,
    protection_observation_id BIGINT NULL,
    approval_type VARCHAR(40) NOT NULL,
    status VARCHAR(20) NOT NULL,
    requested_by_user_id BIGINT NOT NULL,
    requested_at TIMESTAMP(6) NOT NULL,
    due_at TIMESTAMP(6) NULL,
    completed_at TIMESTAMP(6) NULL,
    reason TEXT NULL,
    CONSTRAINT pk_approval_request PRIMARY KEY (approval_request_id),
    CONSTRAINT chk_approval_request_exactly_one_target
        CHECK ((matter_id IS NOT NULL) + (task_id IS NOT NULL) +
               (patent_status_observation_id IS NOT NULL) + (protection_observation_id IS NOT NULL) = 1),
    CONSTRAINT chk_approval_request_status
        CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT fk_approval_request_matter FOREIGN KEY (matter_id)
        REFERENCES legal_matter (matter_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_approval_request_task FOREIGN KEY (task_id)
        REFERENCES task (task_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_approval_request_patent_status_observation FOREIGN KEY (patent_status_observation_id)
        REFERENCES patent_status_observation (status_observation_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_approval_request_protection_observation FOREIGN KEY (protection_observation_id)
        REFERENCES protection_observation (protection_observation_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_approval_request_requested_by_user FOREIGN KEY (requested_by_user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_approval_request_matter_id (matter_id),
    INDEX ix_approval_request_task_id (task_id),
    INDEX ix_approval_request_patent_status_observation_id (patent_status_observation_id),
    INDEX ix_approval_request_protection_observation_id (protection_observation_id),
    INDEX ix_approval_request_requested_by_user_id (requested_by_user_id),
    INDEX ix_approval_request_status_due_at (status, due_at)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE approval_action (
    approval_action_id BIGINT NOT NULL AUTO_INCREMENT,
    approval_request_id BIGINT NOT NULL,
    reviewer_user_id BIGINT NOT NULL,
    step_number SMALLINT NOT NULL,
    decision VARCHAR(20) NOT NULL,
    comments TEXT NULL,
    acted_at TIMESTAMP(6) NULL,
    CONSTRAINT pk_approval_action PRIMARY KEY (approval_action_id),
    CONSTRAINT uq_approval_action_request_step UNIQUE (approval_request_id, step_number),
    CONSTRAINT uq_approval_action_request_reviewer UNIQUE (approval_request_id, reviewer_user_id),
    CONSTRAINT chk_approval_action_step_number CHECK (step_number > 0),
    CONSTRAINT chk_approval_action_decision CHECK (decision IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT fk_approval_action_request FOREIGN KEY (approval_request_id)
        REFERENCES approval_request (approval_request_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_approval_action_reviewer_user FOREIGN KEY (reviewer_user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_approval_action_reviewer_acted_at (reviewer_user_id, acted_at)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE notification (
    notification_id BIGINT NOT NULL AUTO_INCREMENT,
    recipient_user_id BIGINT NOT NULL,
    task_id BIGINT NULL,
    deadline_id BIGINT NULL,
    approval_request_id BIGINT NULL,
    notification_type VARCHAR(40) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    read_at TIMESTAMP(6) NULL,
    delivery_state VARCHAR(20) NOT NULL,
    payload_reference VARCHAR(500) NULL,
    CONSTRAINT pk_notification PRIMARY KEY (notification_id),
    CONSTRAINT chk_notification_at_most_one_target
        CHECK ((task_id IS NOT NULL) + (deadline_id IS NOT NULL) + (approval_request_id IS NOT NULL) <= 1),
    CONSTRAINT chk_notification_delivery_state CHECK (delivery_state IN ('PENDING', 'DELIVERED', 'FAILED')),
    CONSTRAINT fk_notification_recipient_user FOREIGN KEY (recipient_user_id)
        REFERENCES app_user (user_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_notification_task FOREIGN KEY (task_id)
        REFERENCES task (task_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_notification_deadline FOREIGN KEY (deadline_id)
        REFERENCES deadline (deadline_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_notification_approval_request FOREIGN KEY (approval_request_id)
        REFERENCES approval_request (approval_request_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_notification_recipient_read_created (recipient_user_id, read_at, created_at),
    INDEX ix_notification_task_id (task_id),
    INDEX ix_notification_deadline_id (deadline_id),
    INDEX ix_notification_approval_request_id (approval_request_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
