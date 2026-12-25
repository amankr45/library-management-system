package com.aman.LibraryManagementSystem.service.impl;

import com.aman.LibraryManagementSystem.dto.request.BookBatchItemRequest;
import com.aman.LibraryManagementSystem.dto.request.BookRequest;
import com.aman.LibraryManagementSystem.dto.request.CreateBookCopiesRequest;
import com.aman.LibraryManagementSystem.dto.request.UpdateBookCopyStatusRequest;
import com.aman.LibraryManagementSystem.dto.response.BatchImportRowError;
import com.aman.LibraryManagementSystem.dto.response.BookBatchImportResponse;
import com.aman.LibraryManagementSystem.dto.response.BookCopyResponse;
import com.aman.LibraryManagementSystem.dto.response.BookPageResponse;
import com.aman.LibraryManagementSystem.dto.response.BookResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.exception.ResourceInUseException;
import com.aman.LibraryManagementSystem.exception.book.BookCopyNotFoundException;
import com.aman.LibraryManagementSystem.exception.book.BookNotFoundException;
import com.aman.LibraryManagementSystem.exception.book.DuplicateBarcodeException;
import com.aman.LibraryManagementSystem.exception.book.DuplicateBookException;
import com.aman.LibraryManagementSystem.exception.book.InvalidBatchImportException;
import com.aman.LibraryManagementSystem.exception.book.InvalidBookCopyStatusException;
import com.aman.LibraryManagementSystem.mapper.BookMapper;
import com.aman.LibraryManagementSystem.repository.BookCopyRepository;
import com.aman.LibraryManagementSystem.repository.BookCopyStatusCount;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.repository.specification.BookSpecifications;
import com.aman.LibraryManagementSystem.service.BookService;
import com.aman.LibraryManagementSystem.util.CsvParser;
import com.aman.LibraryManagementSystem.util.InputSanitizer;
import com.aman.LibraryManagementSystem.validation.IsbnValidator;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

@Service
public class BookServiceImpl implements BookService {

    public static final long MAX_CSV_FILE_SIZE_BYTES = 5L * 1024L * 1024L;
    public static final int MAX_BATCH_ROWS = 1000;
    public static final int MAX_COPIES_PER_ROW = 1000;

    private static final Pattern AUTHOR_REGEX = Pattern.compile(BookRequest.AUTHOR_PATTERN);

    private final BookRepository repository;
    private final BookCopyRepository bookCopyRepository;
    private final BookIssueRepository bookIssueRepository;
    private final BookMapper mapper;
    private final TransactionTemplate requiresNewTx;

    public BookServiceImpl(
            BookRepository repository,
            BookCopyRepository bookCopyRepository,
            BookIssueRepository bookIssueRepository,
            BookMapper mapper,
            PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.bookCopyRepository = bookCopyRepository;
        this.bookIssueRepository = bookIssueRepository;
        this.mapper = mapper;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    @Transactional
    public BookResponse createBook(BookRequest request) {

        Book book = mapper.toEntity(request);

        if (repository.existsByIsbn(book.getIsbn())) {
            throw new DuplicateBookException(book.getIsbn());
        }

        Book savedBook = repository.save(book);

        int copyCount = request.getCopies() != null ? request.getCopies() : 1;
        List<BookCopy> createdCopies = createCopiesForBook(savedBook, copyCount, null);

        return mapper.toResponse(savedBook, createdCopies);
    }

    @Override
    @Transactional(readOnly = true)
    public BookResponse getBookById(Long id) {

        Book book = repository.findById(id).orElseThrow(() -> new BookNotFoundException(id));

        Map<BookStatus, Long> statusCounts =
                toStatusCountMap(bookCopyRepository.countStatusByBookId(id));

        return mapper.toResponse(book, statusCounts);
    }

    @Override
    @Transactional(readOnly = true)
    public BookPageResponse getAllBooks(
            String search, BookCategory category, BookStatus status, Pageable pageable) {

        Page<Book> books;
        if (search != null && !search.isBlank()) {
            books = repository.searchBooks(search, category, status, pageable);
        } else {
            Specification<Book> specification =
                    Specification.allOf(
                            BookSpecifications.hasCategory(category),
                            BookSpecifications.hasStatus(status));

            books = repository.findAll(specification, pageable);
        }

        List<Long> bookIds = books.getContent().stream().map(Book::getId).toList();

        Map<Long, Map<BookStatus, Long>> statusCountsByBookId =
                bookIds.isEmpty()
                        ? Map.of()
                        : toStatusCountMapByBookId(
                                bookCopyRepository.countStatusByBookIdIn(bookIds));

        List<BookResponse> content =
                books.getContent().stream()
                        .map(
                                book ->
                                        mapper.toResponse(
                                                book,
                                                statusCountsByBookId.getOrDefault(
                                                        book.getId(), Map.of())))
                        .toList();

        return new BookPageResponse(
                content,
                books.getNumber(),
                books.getSize(),
                books.getTotalElements(),
                books.getTotalPages(),
                books.isFirst(),
                books.isLast());
    }

    @Override
    @Transactional
    public BookResponse updateBook(Long id, BookRequest request) {

        Book book = repository.findById(id).orElseThrow(() -> new BookNotFoundException(id));

        String normalizedIsbn = InputSanitizer.normalizeIsbn(request.getIsbn());
        if (!Objects.equals(book.getIsbn(), normalizedIsbn)
                && repository.existsByIsbn(normalizedIsbn)) {
            throw new DuplicateBookException(normalizedIsbn);
        }

        mapper.updateEntity(request, book);

        Book updatedBook = repository.save(book);
        Map<BookStatus, Long> statusCounts =
                toStatusCountMap(bookCopyRepository.countStatusByBookId(id));

        return mapper.toResponse(updatedBook, statusCounts);
    }

    @Override
    @Transactional
    public void deleteBook(Long id) {

        Book book = repository.findById(id).orElseThrow(() -> new BookNotFoundException(id));

        if (bookIssueRepository.existsByBookId(id)) {
            throw new ResourceInUseException(
                    "Cannot delete book with id " + id + " because it has existing issue records.");
        }

        repository.delete(book);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookCopyResponse> getBookCopies(Long bookId) {
        if (!repository.existsById(bookId)) {
            throw new BookNotFoundException(bookId);
        }

        return bookCopyRepository.findByBookIdOrderByIdAsc(bookId).stream()
                .map(mapper::toCopyResponse)
                .toList();
    }

    @Override
    @Transactional
    public List<BookCopyResponse> addBookCopies(Long bookId, CreateBookCopiesRequest request) {
        Book book =
                repository.findById(bookId).orElseThrow(() -> new BookNotFoundException(bookId));

        List<String> barcodes = request != null ? request.getBarcodes() : null;
        int count;
        if (barcodes != null && !barcodes.isEmpty()) {
            count = barcodes.size();
            if (request.getCount() != null && request.getCount() != count) {
                throw new InvalidBatchImportException(
                        "Provided count ("
                                + request.getCount()
                                + ") must match number of barcodes ("
                                + count
                                + ")");
            }
        } else {
            count = (request != null && request.getCount() != null) ? request.getCount() : 1;
        }

        if (count < 1 || count > MAX_COPIES_PER_ROW) {
            throw new InvalidBatchImportException(
                    "Copy count must be between 1 and " + MAX_COPIES_PER_ROW);
        }

        List<BookCopy> created = createCopiesForBook(book, count, barcodes);
        syncBookDerivedStatus(book);

        return created.stream().map(mapper::toCopyResponse).toList();
    }

    @Override
    @Transactional
    public BookCopyResponse updateBookCopyStatus(
            Long bookId, Long copyId, UpdateBookCopyStatusRequest request) {
        Book book =
                repository.findById(bookId).orElseThrow(() -> new BookNotFoundException(bookId));

        BookCopy copy =
                bookCopyRepository
                        .findByIdAndBookId(copyId, bookId)
                        .orElseThrow(() -> new BookCopyNotFoundException(bookId, copyId));

        BookStatus newStatus = request.getStatus();
        if (newStatus == BookStatus.ISSUED) {
            throw new InvalidBookCopyStatusException(
                    "Copy status cannot be set to ISSUED directly; use the issue endpoint instead");
        }

        copy.setStatus(newStatus);
        BookCopy savedCopy = bookCopyRepository.save(copy);
        syncBookDerivedStatus(book);

        return mapper.toCopyResponse(savedCopy);
    }

    @Override
    public BookBatchImportResponse importBooksFromCsv(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidBatchImportException("CSV file must not be empty");
        }
        if (file.getSize() > MAX_CSV_FILE_SIZE_BYTES) {
            throw new InvalidBatchImportException("CSV file exceeds maximum allowed size of 5 MB");
        }

        List<CsvParser.CsvRow> rows;
        try {
            rows = CsvParser.parse(file.getInputStream(), MAX_BATCH_ROWS);
        } catch (CsvParser.RowLimitExceededException ex) {
            throw new InvalidBatchImportException(ex.getMessage());
        } catch (IOException ex) {
            throw new InvalidBatchImportException("Failed to read CSV file: " + ex.getMessage());
        }

        if (rows.size() < 2) {
            throw new InvalidBatchImportException(
                    "CSV file must contain a header row and at least one data row");
        }

        Map<String, Integer> headerIndex = parseHeaderIndex(rows.getFirst().fields());
        List<String> missingColumns = new ArrayList<>();
        for (String required : List.of("title", "author", "isbn", "category")) {
            if (!headerIndex.containsKey(required)) {
                missingColumns.add(required);
            }
        }
        if (!missingColumns.isEmpty()) {
            throw new InvalidBatchImportException(
                    "Missing required CSV column(s): " + String.join(", ", missingColumns));
        }

        Integer copiesIdx = headerIndex.getOrDefault("copies", headerIndex.get("quantity"));
        Integer barcodeIdx = headerIndex.get("barcode");

        List<RowWorkItem> workItems = new ArrayList<>(rows.size() - 1);
        for (int i = 1; i < rows.size(); i++) {
            CsvParser.CsvRow row = rows.get(i);
            List<String> fields = row.fields();
            String title = getField(fields, headerIndex.get("title"));
            String author = getField(fields, headerIndex.get("author"));
            String isbn = getField(fields, headerIndex.get("isbn"));
            String category = getField(fields, headerIndex.get("category"));
            String copiesRaw = copiesIdx != null ? getField(fields, copiesIdx) : null;
            String barcode = barcodeIdx != null ? getField(fields, barcodeIdx) : null;

            workItems.add(
                    new RowWorkItem(
                            row.lineNumber(),
                            title,
                            author,
                            isbn,
                            category,
                            copiesRaw,
                            null,
                            barcode));
        }

        return processWorkItems(workItems);
    }

    @Override
    public BookBatchImportResponse importBooksBatch(List<BookBatchItemRequest> items) {
        if (items == null || items.isEmpty()) {
            throw new InvalidBatchImportException(
                    "Batch import request must contain at least one book");
        }
        if (items.size() > MAX_BATCH_ROWS) {
            throw new InvalidBatchImportException(
                    "Batch import exceeds maximum allowed row limit of " + MAX_BATCH_ROWS);
        }

        List<RowWorkItem> workItems = new ArrayList<>(items.size());
        for (int i = 0; i < items.size(); i++) {
            BookBatchItemRequest item = items.get(i);
            int rowNumber = i + 1;
            if (item == null) {
                workItems.add(new RowWorkItem(rowNumber, null, null, null, null, null, null, null));
            } else {
                workItems.add(
                        new RowWorkItem(
                                rowNumber,
                                item.getTitle(),
                                item.getAuthor(),
                                item.getIsbn(),
                                item.getCategory(),
                                null,
                                item.getCopies(),
                                item.getBarcode()));
            }
        }

        return processWorkItems(workItems);
    }

    private BookBatchImportResponse processWorkItems(List<RowWorkItem> workItems) {
        int succeededRows = 0;
        int failedRows = 0;
        int titlesCreated = 0;
        int existingTitlesMatched = 0;
        int copiesCreated = 0;
        List<BatchImportRowError> errors = new ArrayList<>();

        for (RowWorkItem item : workItems) {
            RowValidationResult validation = validateRow(item);
            if (!validation.valid()) {
                failedRows++;
                errors.add(
                        new BatchImportRowError(
                                item.lineNumber(), item.isbn(), validation.errorMessage()));
                continue;
            }

            try {
                RowUpsertOutcome outcome =
                        requiresNewTx.execute(status -> upsertTitleAndCopies(validation));
                if (outcome != null) {
                    succeededRows++;
                    if (outcome.createdNewTitle()) {
                        titlesCreated++;
                    } else {
                        existingTitlesMatched++;
                    }
                    copiesCreated += outcome.copiesAdded();
                }
            } catch (DuplicateBarcodeException
                    | InvalidBatchImportException
                    | DataIntegrityViolationException ex) {
                failedRows++;
                errors.add(
                        new BatchImportRowError(item.lineNumber(), item.isbn(), ex.getMessage()));
            }
        }

        return new BookBatchImportResponse(
                workItems.size(),
                succeededRows,
                failedRows,
                titlesCreated,
                existingTitlesMatched,
                copiesCreated,
                errors);
    }

    private RowUpsertOutcome upsertTitleAndCopies(RowValidationResult valid) {
        Optional<Book> existingOpt = repository.findByIsbn(valid.normalizedIsbn());
        List<String> barcodes =
                (valid.barcode() != null && !valid.barcode().isBlank())
                        ? List.of(valid.barcode())
                        : null;

        if (existingOpt.isPresent()) {
            Book existing = existingOpt.get();
            createCopiesForBook(existing, valid.copies(), barcodes);
            syncBookDerivedStatus(existing);
            return new RowUpsertOutcome(false, valid.copies());
        } else {
            Book newBook =
                    new Book(
                            valid.title(),
                            valid.author(),
                            valid.normalizedIsbn(),
                            valid.category());
            Book savedBook = repository.save(newBook);
            createCopiesForBook(savedBook, valid.copies(), barcodes);
            return new RowUpsertOutcome(true, valid.copies());
        }
    }

    private RowValidationResult validateRow(RowWorkItem item) {
        List<String> rowErrors = new ArrayList<>();

        String title = InputSanitizer.sanitize(item.title());
        if (title == null || title.isBlank()) {
            rowErrors.add("Title is required");
        } else if (title.length() < 2 || title.length() > 200) {
            rowErrors.add("Title must be between 2 and 200 characters");
        }

        String author = InputSanitizer.sanitize(item.author());
        if (author == null || author.isBlank()) {
            rowErrors.add("Author is required");
        } else if (author.length() < 2 || author.length() > 100) {
            rowErrors.add("Author name must be between 2 and 100 characters");
        } else if (!AUTHOR_REGEX.matcher(author).matches()) {
            rowErrors.add("Author name contains invalid characters");
        }

        String normalizedIsbn = null;
        if (item.isbn() == null || item.isbn().isBlank()) {
            rowErrors.add("ISBN is required");
        } else if (!IsbnValidator.isValidIsbn(item.isbn())) {
            rowErrors.add("Invalid ISBN");
        } else {
            normalizedIsbn = InputSanitizer.normalizeIsbn(item.isbn());
        }

        BookCategory category = null;
        if (item.category() == null || item.category().isBlank()) {
            rowErrors.add("Category is required");
        } else {
            String normalizedCat =
                    item.category()
                            .trim()
                            .toUpperCase(Locale.ROOT)
                            .replace(' ', '_')
                            .replace('-', '_');
            try {
                category = BookCategory.valueOf(normalizedCat);
            } catch (IllegalArgumentException ex) {
                rowErrors.add("Invalid category: " + item.category().trim());
            }
        }

        int copies = 1;
        if (item.copiesRaw() != null && !item.copiesRaw().isBlank()) {
            try {
                copies = Integer.parseInt(item.copiesRaw().trim());
                if (copies < 1 || copies > MAX_COPIES_PER_ROW) {
                    rowErrors.add("Copies must be between 1 and " + MAX_COPIES_PER_ROW);
                }
            } catch (NumberFormatException ex) {
                rowErrors.add("Copies must be a valid integer");
            }
        } else if (item.copiesInt() != null) {
            copies = item.copiesInt();
            if (copies < 1 || copies > MAX_COPIES_PER_ROW) {
                rowErrors.add("Copies must be between 1 and " + MAX_COPIES_PER_ROW);
            }
        }

        String barcode = InputSanitizer.sanitize(item.barcode());
        if (barcode != null && !barcode.isBlank() && copies > 1) {
            rowErrors.add("Custom barcode can only be provided when copies is 1");
        }

        if (!rowErrors.isEmpty()) {
            return new RowValidationResult(
                    false, null, null, null, null, 0, null, String.join("; ", rowErrors));
        }
        return new RowValidationResult(
                true, title, author, normalizedIsbn, category, copies, barcode, null);
    }

    private List<BookCopy> createCopiesForBook(Book book, int count, List<String> customBarcodes) {
        List<BookCopy> created = new ArrayList<>(count);
        long existingCount = bookCopyRepository.countByBookId(book.getId());
        long nextSeq = existingCount + 1;

        for (int i = 0; i < count; i++) {
            String barcode;
            if (customBarcodes != null && i < customBarcodes.size()) {
                barcode = InputSanitizer.sanitize(customBarcodes.get(i));
                if (barcode == null || barcode.isBlank()) {
                    throw new InvalidBatchImportException("Barcode must not be blank");
                }
                if (bookCopyRepository.existsByBarcode(barcode)) {
                    throw new DuplicateBarcodeException(barcode);
                }
            } else {
                barcode = generateUniqueBarcode(book.getIsbn(), nextSeq);
                nextSeq++;
            }

            BookCopy copy = new BookCopy(book, barcode, BookStatus.AVAILABLE);
            created.add(bookCopyRepository.save(copy));
        }

        return created;
    }

    private String generateUniqueBarcode(String isbn, long startingSeq) {
        long seq = startingSeq;
        String candidate = String.format("%s-%03d", isbn, seq);
        while (bookCopyRepository.existsByBarcode(candidate)) {
            seq++;
            candidate = String.format("%s-%03d", isbn, seq);
        }
        return candidate;
    }

    private void syncBookDerivedStatus(Book book) {
        bookCopyRepository.flush();
        Map<BookStatus, Long> statusCounts =
                toStatusCountMap(bookCopyRepository.countStatusByBookId(book.getId()));
        book.setStatus(Book.deriveStatus(statusCounts, book.getStatus()));
        repository.save(book);
    }

    private Map<BookStatus, Long> toStatusCountMap(List<BookCopyStatusCount> rows) {
        if (rows == null || rows.isEmpty()) {
            return Map.of();
        }
        Map<BookStatus, Long> counts = new EnumMap<>(BookStatus.class);
        for (BookCopyStatusCount row : rows) {
            if (row.status() != null && row.copyCount() > 0) {
                counts.merge(row.status(), row.copyCount(), Long::sum);
            }
        }
        return counts;
    }

    private Map<Long, Map<BookStatus, Long>> toStatusCountMapByBookId(
            List<BookCopyStatusCount> rows) {
        if (rows == null || rows.isEmpty()) {
            return Map.of();
        }
        Map<Long, Map<BookStatus, Long>> countsByBookId = new HashMap<>();
        for (BookCopyStatusCount row : rows) {
            if (row.bookId() != null && row.status() != null && row.copyCount() > 0) {
                countsByBookId
                        .computeIfAbsent(row.bookId(), ignored -> new EnumMap<>(BookStatus.class))
                        .merge(row.status(), row.copyCount(), Long::sum);
            }
        }
        return countsByBookId;
    }

    private Map<String, Integer> parseHeaderIndex(List<String> headers) {
        Map<String, Integer> map = new HashMap<>();
        for (int i = 0; i < headers.size(); i++) {
            String key = headers.get(i).trim().toLowerCase(Locale.ROOT);
            if (!key.isEmpty()) {
                map.putIfAbsent(key, i);
            }
        }
        return map;
    }

    private String getField(List<String> fields, Integer idx) {
        if (idx == null || idx < 0 || idx >= fields.size()) {
            return null;
        }
        return fields.get(idx);
    }

    private record RowWorkItem(
            int lineNumber,
            String title,
            String author,
            String isbn,
            String category,
            String copiesRaw,
            Integer copiesInt,
            String barcode) {}

    private record RowValidationResult(
            boolean valid,
            String title,
            String author,
            String normalizedIsbn,
            BookCategory category,
            int copies,
            String barcode,
            String errorMessage) {}

    private record RowUpsertOutcome(boolean createdNewTitle, int copiesAdded) {}
}
