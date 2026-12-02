CREATE TABLE account_invitations (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    role_name         VARCHAR(20)  NOT NULL,
    token_hash        VARCHAR(64)  NOT NULL,
    full_name         VARCHAR(120) NOT NULL,
    first_name        VARCHAR(80)  NULL,
    last_name         VARCHAR(80)  NULL,
    middle_name       VARCHAR(80)  NULL,
    email             VARCHAR(160) NULL,
    phone             VARCHAR(30)  NULL,
    office            VARCHAR(30)  NULL,
    bio               VARCHAR(1000) NULL,
    specialization_id BIGINT       NULL,
    expires_at        DATETIME(6)  NOT NULL,
    used_at           DATETIME(6)  NULL,
    created_by        BIGINT       NOT NULL,
    created_at        DATETIME(6)  NOT NULL,
    updated_at        DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_account_invitations_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_account_invitations_specialization FOREIGN KEY (specialization_id)
        REFERENCES specializations (id),
    CONSTRAINT fk_account_invitations_creator FOREIGN KEY (created_by)
        REFERENCES users (id),
    INDEX idx_account_invitations_expires (expires_at, used_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
