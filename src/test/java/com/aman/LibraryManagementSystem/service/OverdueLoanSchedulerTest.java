package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.enums.IssueStatus;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OverdueLoanSchedulerTest {

    @Mock
    private BookIssueRepository bookIssueRepository;

    private Clock fixedClock;
    private OverdueLoanScheduler scheduler;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(
                Instant.parse("2026-08-30T01:00:00Z"),
                ZoneId.of("UTC")
        );
        scheduler = new OverdueLoanScheduler(bookIssueRepository, fixedClock);
    }

    @Test
    void shouldMarkPastDueIssuedLoansAsOverdueUsingInjectedClock() {
        LocalDate expectedDate = LocalDate.of(2026, 8, 30);

        when(bookIssueRepository.markOverdueIssues(
                IssueStatus.ISSUED,
                IssueStatus.OVERDUE,
                expectedDate
        )).thenReturn(3);

        int updated = scheduler.markOverdueLoans();

        assertEquals(3, updated);
        verify(bookIssueRepository).markOverdueIssues(
                IssueStatus.ISSUED,
                IssueStatus.OVERDUE,
                expectedDate
        );
    }

    @Test
    void shouldBeIdempotentWhenRunRepeatedlyOnSameDay() {
        LocalDate expectedDate = LocalDate.of(2026, 8, 30);

        when(bookIssueRepository.markOverdueIssues(
                IssueStatus.ISSUED,
                IssueStatus.OVERDUE,
                expectedDate
        )).thenReturn(2, 0);

        int firstRun = scheduler.markOverdueLoans();
        int secondRun = scheduler.markOverdueLoans();

        assertEquals(2, firstRun);
        assertEquals(0, secondRun);
        verify(bookIssueRepository, times(2)).markOverdueIssues(
                IssueStatus.ISSUED,
                IssueStatus.OVERDUE,
                expectedDate
        );
    }
}
