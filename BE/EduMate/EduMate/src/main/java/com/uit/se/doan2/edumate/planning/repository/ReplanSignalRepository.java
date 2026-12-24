package com.uit.se.doan2.edumate.planning.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.uit.se.doan2.edumate.planning.domain.ReplanSignal;

public interface ReplanSignalRepository extends JpaRepository<ReplanSignal, ReplanSignal.Key> {
    List<ReplanSignal> findByRunId(long runId);
}
