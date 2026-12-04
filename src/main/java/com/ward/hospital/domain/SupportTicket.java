package com.ward.hospital.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "support_tickets", indexes = {
        @Index(name = "idx_support_tickets_owner", columnList = "owner_id,last_message_at"),
        @Index(name = "idx_support_tickets_last_message", columnList = "last_message_at")
})
public class SupportTicket extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @Column(name = "subject", nullable = false, length = 160)
    private String subject;

    @Column(name = "last_message_at", nullable = false)
    private LocalDateTime lastMessageAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SupportTicketStatus status = SupportTicketStatus.PENDING;

    @OneToMany(mappedBy = "ticket", fetch = FetchType.LAZY)
    @OrderBy("createdAt ASC, id ASC")
    private List<SupportMessage> messages = new ArrayList<>();

    protected SupportTicket() {
    }

    public SupportTicket(User owner, String subject, LocalDateTime lastMessageAt) {
        this.owner = owner;
        this.subject = subject;
        this.lastMessageAt = lastMessageAt;
    }

    public User getOwner() {
        return owner;
    }

    public String getSubject() {
        return subject;
    }

    public LocalDateTime getLastMessageAt() {
        return lastMessageAt;
    }

    public SupportTicketStatus getStatus() {
        return status;
    }

    public void setStatus(SupportTicketStatus status) {
        this.status = status;
    }

    public void setLastMessageAt(LocalDateTime lastMessageAt) {
        this.lastMessageAt = lastMessageAt;
    }

    public List<SupportMessage> getMessages() {
        return messages;
    }

    public void addMessage(SupportMessage message) {
        messages.add(message);
    }
}
