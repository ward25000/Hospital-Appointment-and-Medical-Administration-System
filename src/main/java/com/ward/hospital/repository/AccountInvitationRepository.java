package com.ward.hospital.repository;

import com.ward.hospital.domain.AccountInvitation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AccountInvitationRepository extends JpaRepository<AccountInvitation, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from AccountInvitation i where i.tokenHash = :tokenHash")
    Optional<AccountInvitation> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);
}
