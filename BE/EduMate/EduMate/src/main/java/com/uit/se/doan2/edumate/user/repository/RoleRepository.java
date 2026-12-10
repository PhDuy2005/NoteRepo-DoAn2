package com.uit.se.doan2.edumate.user.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.uit.se.doan2.edumate.user.domain.entity.Role;
import com.uit.se.doan2.edumate.user.domain.entity.RoleCode;

public interface RoleRepository extends JpaRepository<Role, Long> {
    Optional<Role> findByCode(RoleCode code);
}
