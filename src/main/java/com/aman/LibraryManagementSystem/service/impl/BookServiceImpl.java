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
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.repository.specification.BookSpecifications;
import com.aman.LibraryManagementSystem.service.BookService;
import com.aman.LibraryManagementSystem.util.CsvParser;
import com.aman.LibraryManagementSystem.util.InputSanitizer;
import com.aman.LibraryManagementSystem.validation.IsbnValidator;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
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
    private static final int BATCH_CHUNK_SIZE = 50;
    private static final int BARCODE_QUERY_BATCH_SIZE = 1000;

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
        List<BookCopy> createdCopies = createCopiesForBook(savedBook, copyCount, null, 0L);

        return mapper.toResponse(savedBook, createdCopies);
    }

    @Override
    @Transactional(readOnly = true)
    public BookResponse getBookById(Long id) {

        Book book = repository.findById(id).orElseThrow(() -> new BookNotFoundException(id));

        List<BookCopy> copies = bookCopyRepository.findByBookIdOrderByIdAsc(id);

        return mapper.toResponse(book, copies);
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

        Map<Long, List<BookCopy>> copiesByBookId =
                bookIds.isEmpty()
                        ? Map.of()
                        : bookCopyRepository.findByBookIdIn(bookIds).stream()
                                .collect(Collectors.groupingBy(copy -> copy.getBook().getId()));

        List<BookResponse> content =
                books.getContent().stream()
                        .map(
                                book ->
                                        mapper.toResponse(
                                                book,
                                                copiesByBookId.getOrDefault(
                                                        book.getId(), List.of())))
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
        List<BookCopy> copies = bookCopyRepository.findByBookIdOrderByIdAsc(id);

        return mapper.toResponse(updatedBook, copies);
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
        ensureBookAvailable(book);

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
        List<ValidRow> validRows = new ArrayList<>(workItems.size());

        for (RowWorkItem item : workItems) {
            RowValidationResult validation = validateRow(item);
            if (!validation.valid()) {
                failedRows++;
                errors.add(
                        new BatchImportRowError(
                                item.lineNumber(), item.isbn(), validation.errorMessage()));
            } else {
                validRows.add(new ValidRow(item.lineNumber(), item.isbn(), validation));
            }
        }

        for (int start = 0; start < validRows.size(); start += BATCH_CHUNK_SIZE) {
            int end = Math.min(start + BATCH_CHUNK_SIZE, validRows.size());
            List<ValidRow> chunk = validRows.subList(start, end);

            try {
                ChunkOutcome chunkOutcome = requiresNewTx.execute(status -> processChunk(chunk));
                if (chunkOutcome != null) {
                    succeededRows += chunkOutcome.succeededRows();
                    failedRows += chunkOutcome.failedRows();
                    titlesCreated += chunkOutcome.titlesCreated();
                    existingTitlesMatched += chunkOutcome.existingTitlesMatched();
                    copiesCreated += chunkOutcome.copiesCreated();
                    errors.addAll(chunkOutcome.errors());
                }
            } catch (DataIntegrityViolationException ex) {
                for (ValidRow row : chunk) {
                    try {
                        RowUpsertOutcome outcome =
                                requiresNewTx.execute(
                                        status -> upsertTitleAndCopies(row.validation()));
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
                            | DataIntegrityViolationException rowEx) {
                        failedRows++;
                        errors.add(
                                new BatchImportRowError(
                                        row.lineNumber(), row.rawIsbn(), rowEx.getMessage()));
                    }
                }
            }
        }

        errors.sort(Comparator.comparingInt(BatchImportRowError::getLineNumber));

        return new BookBatchImportResponse(
                workItems.size(),
                succeededRows,
                failedRows,
                titlesCreated,
                existingTitlesMatched,
                copiesCreated,
                errors);
    }

    private ChunkOutcome processChunk(List<ValidRow> chunk) {
        Set<String> distinctIsbns = new LinkedHashSet<>();
        for (ValidRow row : chunk) {
            distinctIsbns.add(row.validation().normalizedIsbn());
        }

        Map<String, Book> booksByIsbn = new HashMap<>();
        List<Long> existingBookIds = new ArrayList<>();
        if (!distinctIsbns.isEmpty()) {
            for (Book existing : repository.findByIsbnIn(distinctIsbns)) {
                booksByIsbn.put(existing.getIsbn(), existing);
                existingBookIds.add(existing.getId());
            }
        }

        Map<Long, Long> existingCopyCountsByBookId = new HashMap<>();
        if (!existingBookIds.isEmpty()) {
            for (Object[] countRow : bookCopyRepository.countCopiesByBookIdIn(existingBookIds)) {
                Long bookId = ((Number) countRow[0]).longValue();
                long copyCount = ((Number) countRow[1]).longValue();
                existingCopyCountsByBookId.put(bookId, copyCount);
            }
        }

        Map<String, Long> nextSeqByIsbn = new HashMap<>();
        for (Book existing : booksByIsbn.values()) {
            long existingCount = existingCopyCountsByBookId.getOrDefault(existing.getId(), 0L);
            nextSeqByIsbn.put(existing.getIsbn(), existingCount + 1L);
        }

        Map<String, Long> simulatedNextSeqByIsbn = new HashMap<>(nextSeqByIsbn);
        Set<String> candidateBarcodes = new LinkedHashSet<>();
        for (ValidRow row : chunk) {
            RowValidationResult valid = row.validation();
            if (valid.barcode() != null && !valid.barcode().isBlank()) {
                candidateBarcodes.add(valid.barcode());
                simulatedNextSeqByIsbn.put(
                        valid.normalizedIsbn(),
                        simulatedNextSeqByIsbn.getOrDefault(valid.normalizedIsbn(), 1L) + 1L);
            } else {
                long seq = simulatedNextSeqByIsbn.getOrDefault(valid.normalizedIsbn(), 1L);
                for (int i = 0; i < valid.copies(); i++) {
                    candidateBarcodes.add(formatBarcode(valid.normalizedIsbn(), seq));
                    seq++;
                }
                simulatedNextSeqByIsbn.put(valid.normalizedIsbn(), seq);
            }
        }

        Set<String> checkedBarcodes = new HashSet<>(candidateBarcodes);
        Set<String> takenBarcodes = findExistingBarcodes(checkedBarcodes);

        int succeededRows = 0;
        int failedRows = 0;
        int titlesCreated = 0;
        int existingTitlesMatched = 0;
        int copiesCreated = 0;
        List<BatchImportRowError> chunkErrors = new ArrayList<>();
        List<Book> newBooksToSave = new ArrayList<>();
        List<Book> booksToUpdateStatus = new ArrayList<>();
        Set<Long> updatedBookIds = new HashSet<>();
        List<BookCopy> newCopiesToSave = new ArrayList<>();

        for (ValidRow row : chunk) {
            RowValidationResult valid = row.validation();
            List<String> rowBarcodes;

            if (valid.barcode() != null && !valid.barcode().isBlank()) {
                String customBarcode = valid.barcode();
                if (takenBarcodes.contains(customBarcode)) {
                    failedRows++;
                    chunkErrors.add(
                            new BatchImportRowError(
                                    row.lineNumber(),
                                    row.rawIsbn(),
                                    new DuplicateBarcodeException(customBarcode).getMessage()));
                    continue;
                }
                rowBarcodes = List.of(customBarcode);
                takenBarcodes.add(customBarcode);
                nextSeqByIsbn.put(
                        valid.normalizedIsbn(),
                        nextSeqByIsbn.getOrDefault(valid.normalizedIsbn(), 1L) + 1L);
            } else {
                long startingSeq = nextSeqByIsbn.getOrDefault(valid.normalizedIsbn(), 1L);
                BarcodeAllocation allocation =
                        allocateAutoBarcodes(
                                valid.normalizedIsbn(),
                                valid.copies(),
                                startingSeq,
                                checkedBarcodes,
                                takenBarcodes);
                rowBarcodes = allocation.barcodes();
                nextSeqByIsbn.put(valid.normalizedIsbn(), allocation.nextSeq());
            }

            Book book = booksByIsbn.get(valid.normalizedIsbn());
            boolean createdNewTitle = false;
            if (book == null) {
                book =
                        new Book(
                                valid.title(),
                                valid.author(),
                                valid.normalizedIsbn(),
                                valid.category());
                booksByIsbn.put(valid.normalizedIsbn(), book);
                newBooksToSave.add(book);
                createdNewTitle = true;
            } else if (book.getStatus() != BookStatus.AVAILABLE) {
                book.setStatus(BookStatus.AVAILABLE);
                if (book.getId() != null && updatedBookIds.add(book.getId())) {
                    booksToUpdateStatus.add(book);
                }
            }

            for (String barcode : rowBarcodes) {
                newCopiesToSave.add(new BookCopy(book, barcode, BookStatus.AVAILABLE));
            }

            succeededRows++;
            if (createdNewTitle) {
                titlesCreated++;
            } else {
                existingTitlesMatched++;
            }
            copiesCreated += rowBarcodes.size();
        }

        if (!newBooksToSave.isEmpty()) {
            repository.saveAll(newBooksToSave);
        }
        if (!booksToUpdateStatus.isEmpty()) {
            repository.saveAll(booksToUpdateStatus);
        }
        if (!newCopiesToSave.isEmpty()) {
            bookCopyRepository.saveAll(newCopiesToSave);
        }
        if (!newBooksToSave.isEmpty()
                || !booksToUpdateStatus.isEmpty()
                || !newCopiesToSave.isEmpty()) {
            bookCopyRepository.flush();
        }

        return new ChunkOutcome(
                succeededRows,
                failedRows,
                titlesCreated,
                existingTitlesMatched,
                copiesCreated,
                chunkErrors);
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
            ensureBookAvailable(existing);
            return new RowUpsertOutcome(false, valid.copies());
        } else {
            Book newBook =
                    new Book(
                            valid.title(),
                            valid.author(),
                            valid.normalizedIsbn(),
                            valid.category());
            Book savedBook = repository.save(newBook);
            createCopiesForBook(savedBook, valid.copies(), barcodes, 0L);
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
        long existingCount =
                (customBarcodes != null && !customBarcodes.isEmpty())
                        ? 0L
                        : bookCopyRepository.countByBookId(book.getId());
        return createCopiesForBook(book, count, customBarcodes, existingCount);
    }

    private List<BookCopy> createCopiesForBook(
            Book book, int count, List<String> customBarcodes, long existingCount) {
        List<String> barcodesToCreate;

        if (customBarcodes != null && !customBarcodes.isEmpty()) {
            barcodesToCreate = new ArrayList<>(count);
            Set<String> seenBarcodes = new HashSet<>(count);
            for (int i = 0; i < count; i++) {
                String barcode = InputSanitizer.sanitize(customBarcodes.get(i));
                if (barcode == null || barcode.isBlank()) {
                    throw new InvalidBatchImportException("Barcode must not be blank");
                }
                if (!seenBarcodes.add(barcode)) {
                    throw new DuplicateBarcodeException(barcode);
                }
                barcodesToCreate.add(barcode);
            }

            Set<String> existingBarcodes = findExistingBarcodes(barcodesToCreate);
            for (String barcode : barcodesToCreate) {
                if (existingBarcodes.contains(barcode)) {
                    throw new DuplicateBarcodeException(barcode);
                }
            }
        } else {
            BarcodeAllocation allocation =
                    allocateAutoBarcodes(
                            book.getIsbn(),
                            count,
                            existingCount + 1L,
                            new HashSet<>(),
                            new HashSet<>());
            barcodesToCreate = allocation.barcodes();
        }

        List<BookCopy> copiesToSave = new ArrayList<>(barcodesToCreate.size());
        for (String barcode : barcodesToCreate) {
            copiesToSave.add(new BookCopy(book, barcode, BookStatus.AVAILABLE));
        }

        return bookCopyRepository.saveAll(copiesToSave);
    }

    private BarcodeAllocation allocateAutoBarcodes(
            String isbn,
            int count,
            long startingSeq,
            Set<String> checkedBarcodes,
            Set<String> takenBarcodes) {
        List<String> allocated = new ArrayList<>(count);
        long seq = startingSeq;

        while (allocated.size() < count) {
            int remaining = count - allocated.size();
            List<String> batchCandidates = new ArrayList<>(remaining);
            List<String> uncheckedCandidates = new ArrayList<>();

            while (batchCandidates.size() < remaining) {
                String candidate = formatBarcode(isbn, seq);
                seq++;
                if (takenBarcodes.contains(candidate)) {
                    continue;
                }
                batchCandidates.add(candidate);
                if (!checkedBarcodes.contains(candidate)) {
                    uncheckedCandidates.add(candidate);
                }
            }

            if (!uncheckedCandidates.isEmpty()) {
                checkedBarcodes.addAll(uncheckedCandidates);
                takenBarcodes.addAll(findExistingBarcodes(uncheckedCandidates));
            }

            for (String candidate : batchCandidates) {
                if (!takenBarcodes.contains(candidate)) {
                    allocated.add(candidate);
                    takenBarcodes.add(candidate);
                }
            }
        }

        return new BarcodeAllocation(allocated, seq);
    }

    private Set<String> findExistingBarcodes(Collection<String> barcodes) {
        if (barcodes == null || barcodes.isEmpty()) {
            return new HashSet<>();
        }
        List<String> barcodeList =
                barcodes instanceof List<String> list ? list : new ArrayList<>(barcodes);
        Set<String> existing = new HashSet<>();
        for (int start = 0; start < barcodeList.size(); start += BARCODE_QUERY_BATCH_SIZE) {
            int end = Math.min(start + BARCODE_QUERY_BATCH_SIZE, barcodeList.size());
            existing.addAll(
                    bookCopyRepository.findBarcodesByBarcodeIn(barcodeList.subList(start, end)));
        }
        return existing;
    }

    private String formatBarcode(String isbn, long seq) {
        return String.format("%s-%03d", isbn, seq);
    }

    private void ensureBookAvailable(Book book) {
        if (book.getStatus() != BookStatus.AVAILABLE) {
            book.setStatus(BookStatus.AVAILABLE);
            repository.save(book);
        }
    }

    private void syncBookDerivedStatus(Book book) {
        List<BookCopy> allCopies = bookCopyRepository.findByBookIdOrderByIdAsc(book.getId());
        book.setStatus(Book.deriveStatus(allCopies, book.getStatus()));
        repository.save(book);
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

    private record ValidRow(int lineNumber, String rawIsbn, RowValidationResult validation) {}

    private record ChunkOutcome(
            int succeededRows,
            int failedRows,
            int titlesCreated,
            int existingTitlesMatched,
            int copiesCreated,
            List<BatchImportRowError> errors) {}

    private record BarcodeAllocation(List<String> barcodes, long nextSeq) {}
}
