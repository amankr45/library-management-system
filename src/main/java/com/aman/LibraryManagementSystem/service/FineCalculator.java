package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.config.CirculationProperties;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

@Component
public class FineCalculator {

    private static final BigDecimal ZERO_AMOUNT = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final CirculationProperties properties;

    public FineCalculator(CirculationProperties properties) {
        this.properties = properties;
    }

    public FineCalculationResult calculate(LocalDate dueDate, LocalDate referenceDate) {
        if (dueDate == null || referenceDate == null) {
            return FineCalculationResult.ZERO;
        }

        long rawDaysLate = ChronoUnit.DAYS.between(dueDate, referenceDate);
        int gracePeriodDays = Math.max(0, properties.getFine().getGracePeriodDays());

        if (rawDaysLate <= gracePeriodDays) {
            return FineCalculationResult.ZERO;
        }

        long overdueDays = rawDaysLate - gracePeriodDays;

        BigDecimal dailyRate = properties.getFine().getDailyRate();
        if (dailyRate == null || dailyRate.compareTo(BigDecimal.ZERO) <= 0) {
            return new FineCalculationResult(overdueDays, ZERO_AMOUNT);
        }

        BigDecimal fineAmount =
                dailyRate
                        .multiply(BigDecimal.valueOf(overdueDays))
                        .setScale(2, RoundingMode.HALF_UP);

        BigDecimal maxCap = properties.getFine().getMaxCap();
        if (maxCap != null
                && maxCap.compareTo(BigDecimal.ZERO) > 0
                && fineAmount.compareTo(maxCap) > 0) {
            fineAmount = maxCap.setScale(2, RoundingMode.HALF_UP);
        }

        return new FineCalculationResult(overdueDays, fineAmount);
    }

    public record FineCalculationResult(long overdueDays, BigDecimal fineAmount) {
        public static final FineCalculationResult ZERO = new FineCalculationResult(0L, ZERO_AMOUNT);
    }
}
