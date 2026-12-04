CREATE TABLE support_notifications (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    recipient_id      BIGINT       NOT NULL,
    ticket_id         BIGINT       NOT NULL,
    notification_type VARCHAR(40)  NOT NULL,
    read_at           DATETIME(6)  NULL,
    created_at        DATETIME(6)  NOT NULL,
    updated_at        DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_support_notifications_recipient FOREIGN KEY (recipient_id)
        REFERENCES users (id),
    CONSTRAINT fk_support_notifications_ticket FOREIGN KEY (ticket_id)
        REFERENCES support_tickets (id),
    INDEX idx_support_notifications_recipient_read (recipient_id, read_at, created_at),
    INDEX idx_support_notifications_ticket (ticket_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
