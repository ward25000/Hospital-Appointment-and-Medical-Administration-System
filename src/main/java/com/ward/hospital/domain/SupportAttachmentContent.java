package com.ward.hospital.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "support_attachment_contents")
public class SupportAttachmentContent {

    @Id
    @Column(name = "attachment_id")
    private Long id;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "attachment_id", nullable = false)
    private SupportAttachment attachment;

    @Lob
    @Column(name = "content", nullable = false, columnDefinition = "LONGBLOB")
    private byte[] content;

    protected SupportAttachmentContent() {
    }

    public SupportAttachmentContent(SupportAttachment attachment, byte[] content) {
        this.attachment = attachment;
        this.content = content;
    }

    public SupportAttachment getAttachment() {
        return attachment;
    }

    public byte[] getContent() {
        return content;
    }
}
