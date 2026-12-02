package com.ward.hospital.repository;

import com.ward.hospital.domain.SupportAttachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SupportAttachmentRepository extends JpaRepository<SupportAttachment, Long> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from SupportAttachment a where a.message.ticket.id = :ticketId")
    int deleteAllByTicketId(@Param("ticketId") Long ticketId);
}
