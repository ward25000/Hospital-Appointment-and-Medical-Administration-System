package com.ward.hospital.repository;

import com.ward.hospital.domain.SupportAttachmentContent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface SupportAttachmentContentRepository extends JpaRepository<SupportAttachmentContent, Long> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            delete from SupportAttachmentContent c
            where c.attachment.id in (
                select a.id from SupportAttachment a where a.message.ticket.id = :ticketId
            )
            """)
    int deleteAllByTicketId(@Param("ticketId") Long ticketId);

    @Query("""
            select c from SupportAttachmentContent c
            join fetch c.attachment a
            where a.id = :attachmentId
              and a.message.id = :messageId
              and a.message.ticket.id = :ticketId
            """)
    Optional<SupportAttachmentContent> findDetailed(@Param("ticketId") Long ticketId,
                                                     @Param("messageId") Long messageId,
                                                     @Param("attachmentId") Long attachmentId);
}
