package com.aman.LibraryManagementSystem.config;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "library.fine")
public class FineProperties {

    private BigDecimal dailyRate = new BigDecimal("5.00");
    private int gracePeriodDays = 0;
    private BigDecimal maxAmount = new BigDecimal("100.00");
    private BigDecimal maxUnpaidBalance = new BigDecimal("10.00");

    public FineProperties() {}

    public FineProperties(BigDecimal dailyRate, int gracePeriodDays, BigDecimal maxAmount) {
        this(dailyRate, gracePeriodDays, maxAmount, new BigDecimal("10.00"));
    }

    public FineProperties(
            BigDecimal dailyRate,
            int gracePeriodDays,
            BigDecimal maxAmount,
            BigDecimal maxUnpaidBalance) {
        this.dailyRate = dailyRate;
        this.gracePeriodDays = gracePeriodDays;
        this.maxAmount = maxAmount;
        this.maxUnpaidBalance = maxUnpaidBalance;
    }

    public BigDecimal getDailyRate() {
        return dailyRate;
    }

    public void setDailyRate(BigDecimal dailyRate) {
        this.dailyRate = dailyRate;
    }

    public int getGracePeriodDays() {
        return gracePeriodDays;
    }

    public void setGracePeriodDays(int gracePeriodDays) {
        this.gracePeriodDays = gracePeriodDays;
    }

    public BigDecimal getMaxAmount() {
        return maxAmount;
    }

    public void setMaxAmount(BigDecimal maxAmount) {
        this.maxAmount = maxAmount;
    }

    public BigDecimal getMaxUnpaidBalance() {
        return maxUnpaidBalance;
    }

    public void setMaxUnpaidBalance(BigDecimal maxUnpaidBalance) {
        this.maxUnpaidBalance = maxUnpaidBalance;
    }
}
