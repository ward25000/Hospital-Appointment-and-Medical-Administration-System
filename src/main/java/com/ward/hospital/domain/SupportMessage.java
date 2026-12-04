package com.ward.hospital.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "support_messages", indexes = {
        @Index(name = "idx_support_messages_ticket", columnList = "ticket_id,created_at")
})
public class SupportMessage extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false)
    private SupportTicket ticket;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sender_id")
    private User sender;

    @Enumerated(EnumType.STRING)
    @Column(name = "message_type", nullable = false, length = 20)
    private SupportMessageType type = SupportMessageType.USER;

    @Column(name = "content", nullable = false, length = 4000)
    private String content;

    @OneToMany(mappedBy = "message", fetch = FetchType.LAZY)
    @OrderBy("id ASC")
    private Set<SupportAttachment> attachments = new LinkedHashSet<>();

    protected SupportMessage() {
    }

    public SupportMessage(SupportTicket ticket, User sender, String content) {
        this.ticket = ticket;
        this.sender = sender;
        this.content = content;
    }

    private SupportMessage(SupportTicket ticket, String content, SupportMessageType type) {
        this.ticket = ticket;
        this.content = content;
        this.type = type;
    }

    public static SupportMessage system(SupportTicket ticket, String content) {
        return new SupportMessage(ticket, content, SupportMessageType.SYSTEM);
    }

    public User getSender() {
        return sender;
    }

    public SupportMessageType getType() {
        return type;
    }

    public String getContent() {
        return content;
    }

    public SupportTicket getTicket() {
        return ticket;
    }

    public Set<SupportAttachment> getAttachments() {
        return attachments;
    }

    public void addAttachment(SupportAttachment attachment) {
        attachments.add(attachment);
    }
}
