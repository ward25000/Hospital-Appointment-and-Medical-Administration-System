package com.ward.hospital.repository;

import com.ward.hospital.domain.User;
import com.ward.hospital.domain.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByUsernameIgnoreCaseAndIdNot(String username, Long id);

    List<User> findAllByRoleAndEnabledTrue(Role role);
}
