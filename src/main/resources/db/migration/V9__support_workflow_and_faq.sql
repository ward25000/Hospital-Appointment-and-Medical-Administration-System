ALTER TABLE support_tickets
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'PENDING';

ALTER TABLE support_messages
    MODIFY COLUMN sender_id BIGINT NULL,
    ADD COLUMN message_type VARCHAR(20) NOT NULL DEFAULT 'USER';

CREATE TABLE support_faq_entries (
    id         BIGINT        NOT NULL AUTO_INCREMENT,
    question   VARCHAR(300)  NOT NULL,
    answer     VARCHAR(4000) NOT NULL,
    created_at DATETIME(6)   NOT NULL,
    updated_at DATETIME(6)   NOT NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
