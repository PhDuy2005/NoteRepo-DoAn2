package com.uit.se.doan2.edumate.profile;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CommandReceiptRepository extends JpaRepository<CommandReceipt, Long> {
    Optional<CommandReceipt> findByOwnerIdAndOperationAndIdempotencyKey(Long ownerId, String operation, String key);
}
