package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.availability.domain.entity.BusyBlock;
import com.uit.se.doan2.edumate.availability.repository.BusyBlockRepository;
import com.uit.se.doan2.edumate.planning.domain.ReplanSignal;
import com.uit.se.doan2.edumate.planning.domain.ReplanSignalAck;
import com.uit.se.doan2.edumate.planning.repository.ReplanSignalAckRepository;
import com.uit.se.doan2.edumate.planning.repository.ReplanSignalRepository;
import com.uit.se.doan2.edumate.progress.domain.SessionCheckIn;
import com.uit.se.doan2.edumate.progress.domain.SessionOutcome;
import com.uit.se.doan2.edumate.progress.repository.SessionCheckInRepository;

class ReplanSignalsTest {
    @Test void markerIsImmutableAcrossPatchAndArchive() {
        var block = new BusyBlock(1, "Exam", "ONE_OFF", null, LocalDate.of(2026, 12, 24), 720, 780);
        block.markOneOffCreated(12);
        block.update("Rescheduled", "ONE_OFF", null, LocalDate.of(2026, 12, 25), 780, 840);
        assertThat(block.getReplanOneOffCreateVersion()).isEqualTo(12L);
        block.archive();
        assertThat(block.getReplanOneOffCreateVersion()).isEqualTo(12L);
    }
    @Test void legacyMissedIsCapturedAndOnlyPersistedRunSignalsAreAcknowledged() {
        var blocks = mock(BusyBlockRepository.class);
        var checkIns = mock(SessionCheckInRepository.class);
        var runs = mock(ReplanSignalRepository.class);
        var acks = mock(ReplanSignalAckRepository.class);
        var now = Instant.parse("2026-12-24T10:00:00Z");
        var week = LocalDate.of(2026, 12, 21);
        var old = mock(SessionCheckIn.class);
        when(old.getId()).thenReturn(9L);
        when(old.getLedgerVersion()).thenReturn(0L);
        when(old.getOutcome()).thenReturn(SessionOutcome.MISSED);
        when(checkIns.findByOwnerIdAndPlanIdAndRecordedAtLessThanEqual(1, 2, now)).thenReturn(List.of(old));
        var service = new ReplanSignals(blocks, checkIns, runs, acks);
        assertThat(service.capture(1, week, 2, ZoneOffset.UTC, now))
                .containsExactly(new ReplanSignals.Signal("MISSED", 9));
        when(runs.findByRunId(3)).thenReturn(List.of(new ReplanSignal(3, "MISSED", 9)));
        service.acknowledge(1, week, 2, 4, 3);
        var captured = org.mockito.ArgumentCaptor.forClass(Iterable.class);
        verify(acks).saveAll(captured.capture());
        var rows = (List<?>) captured.getValue();
        assertThat(rows).hasSize(1);
        assertThat(((ReplanSignalAck) rows.getFirst()).getSourceId()).isEqualTo(9L);
    }
    @Test void oneOffMustBeMarkedAndStillOverlapFutureWindow() {
        var blocks = mock(BusyBlockRepository.class);
        var checkIns = mock(SessionCheckInRepository.class);
        var runs = mock(ReplanSignalRepository.class);
        var acks = mock(ReplanSignalAckRepository.class);
        var marked = mock(BusyBlock.class);
        var baseline = mock(BusyBlock.class);
        var past = mock(BusyBlock.class);
        var date = LocalDate.of(2026, 12, 24);
        for (var b : List.of(marked, baseline, past)) {
            when(b.getKind()).thenReturn("ONE_OFF");
        when(b.getLocalDate()).thenReturn(date);
        }
        when(marked.getId()).thenReturn(7L);
        when(marked.getReplanOneOffCreateVersion()).thenReturn(4L);
        when(marked.getStartMinute()).thenReturn((short) 720);
        when(marked.getEndMinute()).thenReturn((short) 780);
        when(past.getId()).thenReturn(8L);
        when(past.getReplanOneOffCreateVersion()).thenReturn(3L);
        when(past.getStartMinute()).thenReturn((short) 480);
        when(past.getEndMinute()).thenReturn((short) 540);
        when(blocks.findByOwnerIdAndArchivedAtIsNull(1L)).thenReturn(List.of(marked, baseline, past));
        var service = new ReplanSignals(blocks, checkIns, runs, acks);
        assertThat(service.capture(1, LocalDate.of(2026, 12, 21), 2, ZoneOffset.UTC,
                Instant.parse("2026-12-24T10:00:00Z")))
                .containsExactly(new ReplanSignals.Signal("ONE_OFF", 7));
    }
}
