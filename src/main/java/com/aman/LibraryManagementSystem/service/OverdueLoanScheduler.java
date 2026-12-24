package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.enums.IssueStatus;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import java.time.Clock;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OverdueLoanScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(OverdueLoanScheduler.class);

    private final BookIssueRepository bookIssueRepository;
    private final Clock clock;

    public OverdueLoanScheduler(BookIssueRepository bookIssueRepository, Clock clock) {
        this.bookIssueRepository = bookIssueRepository;
        this.clock = clock;
    }

    @Scheduled(cron = "${library.circulation.overdue.cron:0 0 1 * * *}")
    @Transactional
    public int markOverdueLoans() {
        LocalDate today = LocalDate.now(clock);
        int updatedCount =
                bookIssueRepository.markOverdueIssues(
                        IssueStatus.ISSUED, IssueStatus.OVERDUE, today);

        LOG.info("Marked {} book issue(s) as OVERDUE as of {}", updatedCount, today);
        return updatedCount;
    }
}
