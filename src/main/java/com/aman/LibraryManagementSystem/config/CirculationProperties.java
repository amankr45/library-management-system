package com.aman.LibraryManagementSystem.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

@ConfigurationProperties(prefix = "library.circulation")
public class CirculationProperties {

    private Fine fine = new Fine();
    private Overdue overdue = new Overdue();

    public Fine getFine() {
        return fine;
    }

    public void setFine(Fine fine) {
        this.fine = fine;
    }

    public Overdue getOverdue() {
        return overdue;
    }

    public void setOverdue(Overdue overdue) {
        this.overdue = overdue;
    }

    public static class Fine {
        private BigDecimal dailyRate = new BigDecimal("1.00");
        private int gracePeriodDays = 0;
        private BigDecimal maxCap = new BigDecimal("50.00");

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

        public BigDecimal getMaxCap() {
            return maxCap;
        }

        public void setMaxCap(BigDecimal maxCap) {
            this.maxCap = maxCap;
        }
    }

    public static class Overdue {
        private String cron = "0 0 1 * * *";
        private boolean enabled = true;

        public String getCron() {
            return cron;
        }

        public void setCron(String cron) {
            this.cron = cron;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }
}
