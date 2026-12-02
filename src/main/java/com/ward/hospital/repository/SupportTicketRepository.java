package com.ward.hospital.repository;

import com.ward.hospital.domain.SupportTicket;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SupportTicketRepository extends JpaRepository<SupportTicket, Long> {

    @EntityGraph(attributePaths = "owner")
    List<SupportTicket> findAllByOrderByLastMessageAtDesc();

    @EntityGraph(attributePaths = "owner")
    List<SupportTicket> findByOwnerIdOrderByLastMessageAtDesc(Long ownerId);

    @EntityGraph(attributePaths = {"owner", "messages", "messages.sender", "messages.attachments"})
    @Query("select distinct t from SupportTicket t where t.id = :id")
    Optional<SupportTicket> findDetailedById(@Param("id") Long id);
}
