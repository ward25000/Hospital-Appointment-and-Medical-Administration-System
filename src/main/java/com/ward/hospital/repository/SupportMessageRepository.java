package com.ward.hospital.repository;

import com.ward.hospital.domain.SupportMessage;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SupportMessageRepository extends JpaRepository<SupportMessage, Long> {

    long countByTicketId(Long ticketId);
}
