package com.aman.LibraryManagementSystem.config;

import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.repository.BookCopyRepository;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class BookCopyMigrationRunner implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(BookCopyMigrationRunner.class);

    private final BookRepository bookRepository;
    private final BookCopyRepository bookCopyRepository;
    private final BookIssueRepository bookIssueRepository;

    public BookCopyMigrationRunner(
            BookRepository bookRepository,
            BookCopyRepository bookCopyRepository,
            BookIssueRepository bookIssueRepository) {
        this.bookRepository = bookRepository;
        this.bookCopyRepository = bookCopyRepository;
        this.bookIssueRepository = bookIssueRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        backfillMissingCopiesAndIssues();
    }

    @Transactional
    public void backfillMissingCopiesAndIssues() {
        List<Book> books = bookRepository.findAll();
        int copiesCreated = 0;

        for (Book book : books) {
            if (!bookCopyRepository.existsByBookId(book.getId())) {
                String barcode = generateLegacyBarcode(book);
                BookStatus copyStatus =
                        book.getStatus() != null ? book.getStatus() : BookStatus.AVAILABLE;
                BookCopy copy = new BookCopy(book, barcode, copyStatus);
                bookCopyRepository.save(copy);
                copiesCreated++;
            }
        }

        List<BookIssue> unlinkedIssues = bookIssueRepository.findByBookCopyIsNull();
        int issuesLinked = 0;

        for (BookIssue issue : unlinkedIssues) {
            List<BookCopy> copies =
                    bookCopyRepository.findByBookIdOrderByIdAsc(issue.getBook().getId());
            if (!copies.isEmpty()) {
                issue.setBookCopy(copies.getFirst());
                bookIssueRepository.save(issue);
                issuesLinked++;
            }
        }

        if (copiesCreated > 0 || issuesLinked > 0) {
            LOG.info(
                    "Backfilled {} book_copies records and linked {} legacy book_issues records.",
                    copiesCreated,
                    issuesLinked);
        }
    }

    private String generateLegacyBarcode(Book book) {
        String base = "LEGACY-" + book.getIsbn() + "-";
        int seq = 1;
        String candidate = base + seq;
        while (bookCopyRepository.existsByBarcode(candidate)) {
            seq++;
            candidate = base + seq;
        }
        return candidate;
    }
}
