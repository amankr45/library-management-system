package com.aman.LibraryManagementSystem.dto.response;

import java.math.BigDecimal;

public class MemberBalanceResponse {
    private Long memberId;
    private BigDecimal unpaidBalance;
    private long unpaidFineCount;
    private long overdueLoanCount;
    private BigDecimal maxUnpaidBalance;
    private boolean checkoutBlocked;

    public MemberBalanceResponse(
            Long memberId,
            BigDecimal unpaidBalance,
            long unpaidFineCount,
            long overdueLoanCount,
            BigDecimal maxUnpaidBalance,
            boolean checkoutBlocked) {
        this.memberId = memberId;
        this.unpaidBalance = unpaidBalance;
        this.unpaidFineCount = unpaidFineCount;
        this.overdueLoanCount = overdueLoanCount;
        this.maxUnpaidBalance = maxUnpaidBalance;
        this.checkoutBlocked = checkoutBlocked;
    }

    public Long getMemberId() {
        return memberId;
    }

    public BigDecimal getUnpaidBalance() {
        return unpaidBalance;
    }

    public long getUnpaidFineCount() {
        return unpaidFineCount;
    }

    public long getOverdueLoanCount() {
        return overdueLoanCount;
    }

    public BigDecimal getMaxUnpaidBalance() {
        return maxUnpaidBalance;
    }

    public boolean isCheckoutBlocked() {
        return checkoutBlocked;
    }
}
