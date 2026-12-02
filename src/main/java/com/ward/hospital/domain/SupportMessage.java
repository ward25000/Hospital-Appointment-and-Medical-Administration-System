package com.ward.hospital.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_id", nullable = false)
    private User sender;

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

    public User getSender() {
        return sender;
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
