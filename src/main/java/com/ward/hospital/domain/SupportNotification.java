package com.ward.hospital.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "support_notifications", indexes = {
        @Index(name = "idx_support_notifications_recipient_read", columnList = "recipient_id,read_at,created_at"),
        @Index(name = "idx_support_notifications_ticket", columnList = "ticket_id")
})
public class SupportNotification extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_id", nullable = false)
    private User recipient;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false)
    private SupportTicket ticket;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_type", nullable = false, length = 40)
    private SupportNotificationType type;

    @Column(name = "sender_name", length = 120)
    private String senderName;

    @Column(name = "read_at")
    private LocalDateTime readAt;

    protected SupportNotification() {
    }

    public SupportNotification(User recipient, SupportTicket ticket, SupportNotificationType type,
                               String senderName) {
        this.recipient = recipient;
        this.ticket = ticket;
        this.type = type;
        this.senderName = senderName;
    }

    public User getRecipient() {
        return recipient;
    }

    public SupportTicket getTicket() {
        return ticket;
    }

    public SupportNotificationType getType() {
        return type;
    }

    public String getSenderName() {
        return senderName;
    }

    public LocalDateTime getReadAt() {
        return readAt;
    }

    public void markRead() {
        if (readAt == null) {
            readAt = LocalDateTime.now();
        }
    }
}
