package com.uit.se.doan2.edumate.planning.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.uit.se.doan2.edumate.planning.domain.ReplanSignalAck;

public interface ReplanSignalAckRepository extends JpaRepository<ReplanSignalAck, ReplanSignalAck.Key> {
    List<ReplanSignalAck> findByOwnerIdAndWeekStart(long ownerId, LocalDate weekStart);
}
