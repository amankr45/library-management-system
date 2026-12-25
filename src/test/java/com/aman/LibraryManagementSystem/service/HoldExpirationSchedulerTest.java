package com.aman.LibraryManagementSystem.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import com.aman.LibraryManagementSystem.config.CirculationProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class HoldExpirationSchedulerTest {

    @Mock private BookHoldService bookHoldService;

    private CirculationProperties circulationProperties;
    private HoldExpirationScheduler scheduler;

    @BeforeEach
    void setUp() {
        circulationProperties = new CirculationProperties();
        scheduler = new HoldExpirationScheduler(bookHoldService, circulationProperties);
    }

    @Test
    void shouldDelegateToBookHoldServiceWhenEnabled() {
        circulationProperties.getHolds().setEnabled(true);
        when(bookHoldService.expireOverdueHolds()).thenReturn(2);

        int expired = scheduler.expireOverdueHolds();

        assertEquals(2, expired);
        verify(bookHoldService).expireOverdueHolds();
    }

    @Test
    void shouldSkipExpirationWhenDisabled() {
        circulationProperties.getHolds().setEnabled(false);

        int expired = scheduler.expireOverdueHolds();

        assertEquals(0, expired);
        verify(bookHoldService, never()).expireOverdueHolds();
    }
}
