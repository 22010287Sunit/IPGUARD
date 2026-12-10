ALTER TABLE app_user
    DROP CHECK chk_app_user_account_status,
    ADD CONSTRAINT chk_app_user_account_status
        CHECK (account_status IN ('ACTIVE', 'DISABLED'));
