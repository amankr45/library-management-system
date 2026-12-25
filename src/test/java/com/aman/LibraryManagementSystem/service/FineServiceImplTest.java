package com.aman.LibraryManagementSystem.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.aman.LibraryManagementSystem.dto.response.FinePageResponse;
import com.aman.LibraryManagementSystem.dto.response.FineResponse;
import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.entity.Fine;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.FineStatus;
import com.aman.LibraryManagementSystem.exception.fine.FineAlreadySettledException;
import com.aman.LibraryManagementSystem.exception.fine.FineNotFoundException;
import com.aman.LibraryManagementSystem.exception.fine.InvalidFinePaymentException;
import com.aman.LibraryManagementSystem.mapper.FineMapper;
import com.aman.LibraryManagementSystem.repository.FineRepository;
import com.aman.LibraryManagementSystem.service.impl.FineServiceImpl;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

@ExtendWith(MockitoExtension.class)
class FineServiceImplTest {

    @Mock private FineRepository fineRepository;

    @Mock private FineMapper fineMapper;

    private Clock fixedClock;
    private FineServiceImpl fineService;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(Instant.parse("2026-09-05T10:00:00Z"), ZoneId.of("UTC"));
        fineService = new FineServiceImpl(fineRepository, fineMapper, fixedClock);
    }

    @Test
    void shouldGetPaginatedFinesFilteredByMemberAndStatus() {
        Pageable pageable = PageRequest.of(0, 20);
        Fine fine = mock(Fine.class);
        FineResponse fineResponse =
                new FineResponse(
                        10L,
                        1L,
                        2L,
                        4L,
                        new BigDecimal("4.00"),
                        FineStatus.UNPAID,
                        LocalDate.of(2026, 9, 1),
                        null,
                        null);

        Page<Fine> page = new PageImpl<>(List.of(fine), pageable, 1);

        when(fineRepository.findAll(any(Specification.class), eq(pageable))).thenReturn(page);
        when(fineMapper.toResponse(fine)).thenReturn(fineResponse);

        FinePageResponse result = fineService.getFines(2L, FineStatus.UNPAID, pageable);

        assertEquals(1, result.getContent().size());
        assertEquals(10L, result.getContent().get(0).getId());
        assertEquals(0, result.getPage());
        assertEquals(20, result.getSize());
        assertEquals(1L, result.getTotalElements());
        assertTrue(result.isFirst());
        assertTrue(result.isLast());
    }

    @Test
    void shouldPayUnpaidFineSuccessfully() {
        BookIssue issue = mock(BookIssue.class);
        Member member = mock(Member.class);
        Fine fine =
                new Fine(
                        issue,
                        member,
                        3L,
                        new BigDecimal("3.00"),
                        FineStatus.UNPAID,
                        LocalDate.of(2026, 9, 1));
        FineResponse expectedResponse =
                new FineResponse(
                        10L,
                        1L,
                        2L,
                        3L,
                        new BigDecimal("3.00"),
                        FineStatus.PAID,
                        LocalDate.of(2026, 9, 1),
                        LocalDate.of(2026, 9, 5),
                        null);

        when(fineRepository.findById(10L)).thenReturn(Optional.of(fine));
        when(fineRepository.save(fine)).thenReturn(fine);
        when(fineMapper.toResponse(fine)).thenReturn(expectedResponse);

        FineResponse result = fineService.payFine(10L);

        assertSame(expectedResponse, result);
        assertEquals(FineStatus.PAID, fine.getStatus());
        assertEquals(new BigDecimal("3.00"), fine.getAmountPaid());
        assertEquals(new BigDecimal("0.00"), fine.getRemainingAmount());
        assertEquals(LocalDate.of(2026, 9, 5), fine.getSettledDate());
        verify(issue).setFinePaid(true);
        verify(fineRepository).save(fine);
    }

    @Test
    void shouldWaiveUnpaidFineWithReasonSuccessfully() {
        BookIssue issue = mock(BookIssue.class);
        Member member = mock(Member.class);
        Fine fine =
                new Fine(
                        issue,
                        member,
                        3L,
                        new BigDecimal("3.00"),
                        FineStatus.UNPAID,
                        LocalDate.of(2026, 9, 1));
        FineResponse expectedResponse =
                new FineResponse(
                        10L,
                        1L,
                        2L,
                        3L,
                        new BigDecimal("3.00"),
                        FineStatus.WAIVED,
                        LocalDate.of(2026, 9, 1),
                        LocalDate.of(2026, 9, 5),
                        "First-time late return");

        when(fineRepository.findById(10L)).thenReturn(Optional.of(fine));
        when(fineRepository.save(fine)).thenReturn(fine);
        when(fineMapper.toResponse(fine)).thenReturn(expectedResponse);

        FineResponse result = fineService.waiveFine(10L, "  First-time late return  ");

        assertSame(expectedResponse, result);
        assertEquals(FineStatus.WAIVED, fine.getStatus());
        assertEquals(LocalDate.of(2026, 9, 5), fine.getSettledDate());
        assertEquals("First-time late return", fine.getWaiverReason());
        verify(fineRepository).save(fine);
    }

    @Test
    void shouldRejectPayingAlreadyPaidFine() {
        Fine fine =
                new Fine(
                        mock(BookIssue.class),
                        mock(Member.class),
                        3L,
                        new BigDecimal("3.00"),
                        FineStatus.PAID,
                        LocalDate.of(2026, 9, 1));

        when(fineRepository.findById(10L)).thenReturn(Optional.of(fine));

        assertThrows(FineAlreadySettledException.class, () -> fineService.payFine(10L));

        verify(fineRepository, never()).save(any());
    }

    @Test
    void shouldRejectWaivingAlreadyWaivedFine() {
        Fine fine =
                new Fine(
                        mock(BookIssue.class),
                        mock(Member.class),
                        3L,
                        new BigDecimal("3.00"),
                        FineStatus.WAIVED,
                        LocalDate.of(2026, 9, 1));

        when(fineRepository.findById(10L)).thenReturn(Optional.of(fine));

        assertThrows(
                FineAlreadySettledException.class,
                () -> fineService.waiveFine(10L, "Duplicate waiver"));

        verify(fineRepository, never()).save(any());
    }

    @Test
    void shouldThrowFineNotFoundExceptionForUnknownFineId() {
        when(fineRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(FineNotFoundException.class, () -> fineService.payFine(999L));
        assertThrows(
                FineNotFoundException.class,
                () -> fineService.recordPayment(999L, new BigDecimal("1.00")));
        assertThrows(FineNotFoundException.class, () -> fineService.waiveFine(999L, "Reason"));
        assertThrows(FineNotFoundException.class, () -> fineService.getFineById(999L));
    }

    @Test
    void shouldApplyPartialPaymentWithoutSettlingFine() {
        BookIssue issue = mock(BookIssue.class);
        Member member = mock(Member.class);
        Fine fine =
                new Fine(
                        issue,
                        member,
                        10L,
                        new BigDecimal("15.00"),
                        FineStatus.UNPAID,
                        LocalDate.of(2026, 9, 1));
        FineResponse expectedResponse =
                new FineResponse(
                        10L,
                        1L,
                        2L,
                        10L,
                        new BigDecimal("15.00"),
                        new BigDecimal("6.00"),
                        new BigDecimal("9.00"),
                        FineStatus.UNPAID,
                        LocalDate.of(2026, 9, 1),
                        null,
                        null);

        when(fineRepository.findById(10L)).thenReturn(Optional.of(fine));
        when(fineRepository.save(fine)).thenReturn(fine);
        when(fineMapper.toResponse(fine)).thenReturn(expectedResponse);

        FineResponse result = fineService.recordPayment(10L, new BigDecimal("6.00"));

        assertSame(expectedResponse, result);
        assertEquals(FineStatus.UNPAID, fine.getStatus());
        assertEquals(new BigDecimal("6.00"), fine.getAmountPaid());
        assertEquals(new BigDecimal("9.00"), fine.getRemainingAmount());
        assertNull(fine.getSettledDate());
        verify(issue, never()).setFinePaid(true);
        verify(fineRepository).save(fine);
    }

    @Test
    void shouldSettleFineAndSyncBookIssueFinePaidWhenPartialPaymentsReachFullAmount() {
        BookIssue issue = mock(BookIssue.class);
        Member member = mock(Member.class);
        Fine fine =
                new Fine(
                        issue,
                        member,
                        10L,
                        new BigDecimal("15.00"),
                        FineStatus.UNPAID,
                        LocalDate.of(2026, 9, 1));
        fine.setAmountPaid(new BigDecimal("6.00"));
        FineResponse expectedResponse =
                new FineResponse(
                        10L,
                        1L,
                        2L,
                        10L,
                        new BigDecimal("15.00"),
                        new BigDecimal("15.00"),
                        new BigDecimal("0.00"),
                        FineStatus.PAID,
                        LocalDate.of(2026, 9, 1),
                        LocalDate.of(2026, 9, 5),
                        null);

        when(fineRepository.findById(10L)).thenReturn(Optional.of(fine));
        when(fineRepository.save(fine)).thenReturn(fine);
        when(fineMapper.toResponse(fine)).thenReturn(expectedResponse);

        FineResponse result = fineService.recordPayment(10L, new BigDecimal("9.00"));

        assertSame(expectedResponse, result);
        assertEquals(FineStatus.PAID, fine.getStatus());
        assertEquals(new BigDecimal("15.00"), fine.getAmountPaid());
        assertEquals(new BigDecimal("0.00"), fine.getRemainingAmount());
        assertEquals(LocalDate.of(2026, 9, 5), fine.getSettledDate());
        verify(issue).setFinePaid(true);
        verify(fineRepository).save(fine);
    }

    @Test
    void shouldRejectZeroNegativeAndOverpayingAmounts() {
        BookIssue issue = mock(BookIssue.class);
        Member member = mock(Member.class);
        Fine fine =
                new Fine(
                        issue,
                        member,
                        5L,
                        new BigDecimal("10.00"),
                        FineStatus.UNPAID,
                        LocalDate.of(2026, 9, 1));
        fine.setAmountPaid(new BigDecimal("4.00"));

        when(fineRepository.findById(10L)).thenReturn(Optional.of(fine));

        assertThrows(
                InvalidFinePaymentException.class,
                () -> fineService.recordPayment(10L, BigDecimal.ZERO));
        assertThrows(
                InvalidFinePaymentException.class,
                () -> fineService.recordPayment(10L, new BigDecimal("-2.00")));
        assertThrows(
                InvalidFinePaymentException.class,
                () -> fineService.recordPayment(10L, new BigDecimal("6.01")));
        assertThrows(InvalidFinePaymentException.class, () -> fineService.recordPayment(10L, null));

        verify(fineRepository, never()).save(any());
        verify(issue, never()).setFinePaid(true);
    }

    @Test
    void shouldRejectPartialPaymentOnAlreadySettledFine() {
        Fine fine =
                new Fine(
                        mock(BookIssue.class),
                        mock(Member.class),
                        3L,
                        new BigDecimal("3.00"),
                        FineStatus.PAID,
                        LocalDate.of(2026, 9, 1));

        when(fineRepository.findById(10L)).thenReturn(Optional.of(fine));

        assertThrows(
                FineAlreadySettledException.class,
                () -> fineService.recordPayment(10L, new BigDecimal("1.00")));

        verify(fineRepository, never()).save(any());
    }
}
