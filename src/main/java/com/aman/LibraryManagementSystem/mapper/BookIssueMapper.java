package com.aman.LibraryManagementSystem.mapper;

import com.aman.LibraryManagementSystem.dto.response.BookIssueResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.FineStatus;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

@Component
public class BookIssueMapper {

    public BookIssue toEntity(
            Book book,
            Member member,
            LocalDate issueDate,
            LocalDate dueDate,
            IssueStatus issueStatus) {
        return new BookIssue(book, null, member, issueDate, dueDate, null, issueStatus);
    }

    public BookIssue toEntity(
            Book book,
            BookCopy bookCopy,
            Member member,
            LocalDate issueDate,
            LocalDate dueDate,
            IssueStatus issueStatus) {
        return new BookIssue(book, bookCopy, member, issueDate, dueDate, null, issueStatus);
    }

    public BookIssueResponse toResponse(BookIssue bookIssue) {
        BigDecimal fineAmount =
                bookIssue.getFineAmount() != null
                        ? bookIssue.getFineAmount()
                        : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BookCopy copy = bookIssue.getBookCopy();

        return new BookIssueResponse(
                bookIssue.getId(),
                bookIssue.getBook().getId(),
                copy != null ? copy.getId() : null,
                copy != null ? copy.getBarcode() : null,
                bookIssue.getMember().getId(),
                bookIssue.getIssueDate(),
                bookIssue.getDueDate(),
                bookIssue.getReturnDate(),
                bookIssue.getIssueStatus(),
                bookIssue.getOverdueDays(),
                fineAmount,
                bookIssue.isFinePaid(),
                null,
                bookIssue.getRenewalCount());
    }

    public BookIssueResponse toResponse(
            BookIssue bookIssue, long overdueDays, BigDecimal fineAmount, FineStatus fineStatus) {
        BookCopy copy = bookIssue.getBookCopy();
        return new BookIssueResponse(
                bookIssue.getId(),
                bookIssue.getBook().getId(),
                copy != null ? copy.getId() : null,
                copy != null ? copy.getBarcode() : null,
                bookIssue.getMember().getId(),
                bookIssue.getIssueDate(),
                bookIssue.getDueDate(),
                bookIssue.getReturnDate(),
                effectiveStatus,
                effectiveOverdueDays,
                effectiveFineAmount,
                bookIssue.isFinePaid(),
                null,
                bookIssue.getRenewalCount());
    }

    public BookIssueResponse toResponse(
            BookIssue bookIssue, Long overdueDays, BigDecimal fineAmount, FineStatus fineStatus) {
        BookCopy copy = bookIssue.getBookCopy();
        int days = overdueDays != null ? Math.toIntExact(overdueDays) : 0;
        boolean finePaid = fineStatus == FineStatus.PAID || bookIssue.isFinePaid();
        return new BookIssueResponse(
                bookIssue.getId(),
                bookIssue.getBook().getId(),
                copy != null ? copy.getId() : null,
                copy != null ? copy.getBarcode() : null,
                bookIssue.getMember().getId(),
                bookIssue.getIssueDate(),
                bookIssue.getDueDate(),
                bookIssue.getReturnDate(),
                bookIssue.getIssueStatus(),
                days,
                fineAmount,
                finePaid,
                fineStatus,
                bookIssue.isFinePaid(),
                bookIssue.getRenewalCount());
    }

    public BookIssueResponse toResponse(
            BookIssue bookIssue,
            IssueStatus effectiveStatus,
            int effectiveOverdueDays,
            BigDecimal effectiveFineAmount) {
        BookCopy copy = bookIssue.getBookCopy();
        return new BookIssueResponse(
                bookIssue.getId(),
                bookIssue.getBook().getId(),
                copy != null ? copy.getId() : null,
                copy != null ? copy.getBarcode() : null,
                bookIssue.getMember().getId(),
                bookIssue.getIssueDate(),
                bookIssue.getDueDate(),
                bookIssue.getReturnDate(),
                effectiveStatus,
                effectiveOverdueDays,
                effectiveFineAmount,
                null,
                bookIssue.isFinePaid(),
                bookIssue.getRenewalCount());
    }
}
