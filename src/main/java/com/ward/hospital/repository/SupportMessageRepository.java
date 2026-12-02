package com.ward.hospital.repository;

import com.ward.hospital.domain.SupportMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SupportMessageRepository extends JpaRepository<SupportMessage, Long> {

    long countByTicketId(Long ticketId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from SupportMessage m where m.ticket.id = :ticketId")
    int deleteAllByTicketId(@Param("ticketId") Long ticketId);
}
