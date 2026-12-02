CREATE TABLE support_attachments (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    message_id  BIGINT        NOT NULL,
    file_name   VARCHAR(255)  NOT NULL,
    content_type VARCHAR(30)  NOT NULL,
    file_size   BIGINT        NOT NULL,
    created_at  DATETIME(6)   NOT NULL,
    updated_at  DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_support_attachments_message FOREIGN KEY (message_id)
        REFERENCES support_messages (id) ON DELETE CASCADE,
    INDEX idx_support_attachments_message (message_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE support_attachment_contents (
    attachment_id BIGINT   NOT NULL,
    content       LONGBLOB NOT NULL,
    PRIMARY KEY (attachment_id),
    CONSTRAINT fk_support_attachment_contents_attachment FOREIGN KEY (attachment_id)
        REFERENCES support_attachments (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
