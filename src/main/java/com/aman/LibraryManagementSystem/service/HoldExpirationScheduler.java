package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.config.CirculationProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class HoldExpirationScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(HoldExpirationScheduler.class);

    private final BookHoldService bookHoldService;
    private final CirculationProperties circulationProperties;

    public HoldExpirationScheduler(
            BookHoldService bookHoldService, CirculationProperties circulationProperties) {
        this.bookHoldService = bookHoldService;
        this.circulationProperties = circulationProperties;
    }

    @Scheduled(cron = "${library.circulation.holds.cron:0 */15 * * * *}")
    public int expireOverdueHolds() {
        if (!circulationProperties.getHolds().isEnabled()) {
            return 0;
        }
        int expiredCount = bookHoldService.expireOverdueHolds();
        LOG.info("Expired {} overdue READY_FOR_PICKUP book hold(s)", expiredCount);
        return expiredCount;
    }
}
