package com.ward.hospital.repository;

import com.ward.hospital.domain.SupportFaqEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SupportFaqEntryRepository extends JpaRepository<SupportFaqEntry, Long> {

    List<SupportFaqEntry> findAllByOrderByCreatedAtAscIdAsc();
}
