package com.ward.hospital.repository;

import com.ward.hospital.domain.SupportNotification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SupportNotificationRepository extends JpaRepository<SupportNotification, Long> {

    @EntityGraph(attributePaths = "ticket")
    List<SupportNotification> findAllByRecipientIdAndReadAtIsNullOrderByCreatedAtAscIdAsc(Long recipientId);

    @Modifying
    @Query("delete from SupportNotification n where n.ticket.id = :ticketId")
    int deleteAllByTicketId(@Param("ticketId") Long ticketId);
}
