ALTER TABLE app_user
    ADD COLUMN failed_login_attempts INT NOT NULL DEFAULT 0,
    ADD COLUMN locked_at TIMESTAMP(6) NULL,
    ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE app_user
    DROP CHECK chk_app_user_account_status,
    ADD CONSTRAINT chk_app_user_account_status
        CHECK (account_status IN ('ACTIVE', 'DISABLED', 'LOCKED'));
