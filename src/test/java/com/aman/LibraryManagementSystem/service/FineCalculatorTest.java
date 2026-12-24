package com.aman.LibraryManagementSystem.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.aman.LibraryManagementSystem.config.CirculationProperties;
import com.aman.LibraryManagementSystem.service.FineCalculator.FineCalculationResult;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FineCalculatorTest {

    private CirculationProperties properties;
    private FineCalculator fineCalculator;

    @BeforeEach
    void setUp() {
        properties = new CirculationProperties();
        properties.getFine().setDailyRate(new BigDecimal("2.50"));
        properties.getFine().setGracePeriodDays(2);
        properties.getFine().setMaxCap(new BigDecimal("20.00"));
        fineCalculator = new FineCalculator(properties);
    }

    @Test
    void shouldReturnZeroWhenReturnedBeforeDueDate() {
        LocalDate dueDate = LocalDate.of(2026, 8, 20);
        LocalDate returnDate = LocalDate.of(2026, 8, 18);

        FineCalculationResult result = fineCalculator.calculate(dueDate, returnDate);

        assertEquals(0L, result.overdueDays());
        assertEquals(new BigDecimal("0.00"), result.fineAmount());
    }

    @Test
    void shouldReturnZeroWhenReturnedOnDueDate() {
        LocalDate dueDate = LocalDate.of(2026, 8, 20);

        FineCalculationResult result = fineCalculator.calculate(dueDate, dueDate);

        assertEquals(0L, result.overdueDays());
        assertEquals(new BigDecimal("0.00"), result.fineAmount());
    }

    @Test
    void shouldReturnZeroWhenReturnedWithinGracePeriod() {
        LocalDate dueDate = LocalDate.of(2026, 8, 20);
        LocalDate returnDate = LocalDate.of(2026, 8, 22); // 2 days late == grace period

        FineCalculationResult result = fineCalculator.calculate(dueDate, returnDate);

        assertEquals(0L, result.overdueDays());
        assertEquals(new BigDecimal("0.00"), result.fineAmount());
    }

    @Test
    void shouldComputeFineForDaysBeyondGracePeriod() {
        LocalDate dueDate = LocalDate.of(2026, 8, 20);
        LocalDate returnDate = LocalDate.of(2026, 8, 25); // 5 days late - 2 grace = 3 overdue days

        FineCalculationResult result = fineCalculator.calculate(dueDate, returnDate);

        assertEquals(3L, result.overdueDays());
        assertEquals(new BigDecimal("7.50"), result.fineAmount());
    }

    @Test
    void shouldEnforceMaximumFineCap() {
        LocalDate dueDate = LocalDate.of(2026, 8, 1);
        LocalDate returnDate =
                LocalDate.of(
                        2026, 8,
                        23); // 22 days late - 2 grace = 20 overdue days -> $50 capped at $20

        FineCalculationResult result = fineCalculator.calculate(dueDate, returnDate);

        assertEquals(20L, result.overdueDays());
        assertEquals(new BigDecimal("20.00"), result.fineAmount());
    }

    @Test
    void shouldReturnZeroWhenDatesAreNull() {
        FineCalculationResult result = fineCalculator.calculate(null, LocalDate.of(2026, 8, 20));

        assertEquals(0L, result.overdueDays());
        assertEquals(new BigDecimal("0.00"), result.fineAmount());
    }
}
