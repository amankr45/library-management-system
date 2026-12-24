package com.aman.LibraryManagementSystem.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@ConfigurationProperties(prefix = "library.fine")
public class FineProperties {

    private BigDecimal dailyRate = new BigDecimal("5.00");
    private int gracePeriodDays = 0;
    private BigDecimal maxAmount = new BigDecimal("100.00");

    public FineProperties() {
    }

    public FineProperties(BigDecimal dailyRate, int gracePeriodDays, BigDecimal maxAmount) {
        this.dailyRate = dailyRate;
        this.gracePeriodDays = gracePeriodDays;
        this.maxAmount = maxAmount;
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
}
