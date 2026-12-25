package com.aman.LibraryManagementSystem.service.impl;

import com.aman.LibraryManagementSystem.dto.response.FinePageResponse;
import com.aman.LibraryManagementSystem.dto.response.FineResponse;
import com.aman.LibraryManagementSystem.entity.Fine;
import com.aman.LibraryManagementSystem.enums.FineStatus;
import com.aman.LibraryManagementSystem.exception.fine.FineAlreadySettledException;
import com.aman.LibraryManagementSystem.exception.fine.FineNotFoundException;
import com.aman.LibraryManagementSystem.exception.fine.InvalidFinePaymentException;
import com.aman.LibraryManagementSystem.mapper.FineMapper;
import com.aman.LibraryManagementSystem.repository.FineRepository;
import com.aman.LibraryManagementSystem.repository.specification.FineSpecifications;
import com.aman.LibraryManagementSystem.service.FineService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FineServiceImpl implements FineService {

    private final FineRepository fineRepository;
    private final FineMapper fineMapper;
    private final Clock clock;

    public FineServiceImpl(FineRepository fineRepository, FineMapper fineMapper, Clock clock) {
        this.fineRepository = fineRepository;
        this.fineMapper = fineMapper;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public FinePageResponse getFines(Long memberId, FineStatus status, Pageable pageable) {
        Specification<Fine> specification =
                Specification.allOf(
                        FineSpecifications.hasMemberId(memberId),
                        FineSpecifications.hasStatus(status));

        Page<Fine> fines = fineRepository.findAll(specification, pageable);

        List<FineResponse> content =
                fines.getContent().stream().map(fineMapper::toResponse).toList();

        return new FinePageResponse(
                content,
                fines.getNumber(),
                fines.getSize(),
                fines.getTotalElements(),
                fines.getTotalPages(),
                fines.isFirst(),
                fines.isLast());
    }

    @Override
    @Transactional(readOnly = true)
    public FineResponse getFineById(Long fineId) {
        Fine fine =
                fineRepository
                        .findById(fineId)
                        .orElseThrow(() -> new FineNotFoundException(fineId));

        return fineMapper.toResponse(fine);
    }

    @Override
    @Transactional
    public FineResponse payFine(Long fineId) {
        Fine fine =
                fineRepository
                        .findById(fineId)
                        .orElseThrow(() -> new FineNotFoundException(fineId));

        if (fine.getStatus() != FineStatus.UNPAID) {
            throw new FineAlreadySettledException(
                    "Fine with id "
                            + fineId
                            + " has already been settled with status : "
                            + fine.getStatus());
        }

        fine.setAmountPaid(fine.getAmount().setScale(2, RoundingMode.HALF_UP));
        fine.setStatus(FineStatus.PAID);
        fine.setSettledDate(LocalDate.now(clock));
        if (fine.getBookIssue() != null) {
            fine.getBookIssue().setFinePaid(true);
        }

        Fine savedFine = fineRepository.save(fine);
        return fineMapper.toResponse(savedFine);
    }

    @Override
    @Transactional
    public FineResponse recordPayment(Long fineId, BigDecimal amount) {
        Fine fine =
                fineRepository
                        .findById(fineId)
                        .orElseThrow(() -> new FineNotFoundException(fineId));

        if (fine.getStatus() != FineStatus.UNPAID) {
            throw new FineAlreadySettledException(
                    "Fine with id "
                            + fineId
                            + " has already been settled with status : "
                            + fine.getStatus());
        }

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidFinePaymentException("Payment amount must be greater than zero.");
        }

        BigDecimal normalizedPayment = amount.setScale(2, RoundingMode.HALF_UP);
        if (normalizedPayment.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidFinePaymentException("Payment amount must be greater than zero.");
        }

        BigDecimal remainingAmount = fine.getRemainingAmount();
        if (normalizedPayment.compareTo(remainingAmount) > 0) {
            throw new InvalidFinePaymentException(
                    "Payment amount "
                            + normalizedPayment
                            + " exceeds remaining fine balance of "
                            + remainingAmount);
        }

        BigDecimal updatedAmountPaid =
                fine.getAmountPaid().add(normalizedPayment).setScale(2, RoundingMode.HALF_UP);
        fine.setAmountPaid(updatedAmountPaid);

        if (updatedAmountPaid.compareTo(fine.getAmount().setScale(2, RoundingMode.HALF_UP)) == 0) {
            fine.setStatus(FineStatus.PAID);
            fine.setSettledDate(LocalDate.now(clock));
            if (fine.getBookIssue() != null) {
                fine.getBookIssue().setFinePaid(true);
            }
        }

        Fine savedFine = fineRepository.save(fine);
        return fineMapper.toResponse(savedFine);
    }

    @Override
    @Transactional
    public FineResponse waiveFine(Long fineId, String reason) {
        Fine fine =
                fineRepository
                        .findById(fineId)
                        .orElseThrow(() -> new FineNotFoundException(fineId));

        if (fine.getStatus() != FineStatus.UNPAID) {
            throw new FineAlreadySettledException(
                    "Fine with id "
                            + fineId
                            + " has already been settled with status : "
                            + fine.getStatus());
        }

        String normalizedReason = (reason != null && !reason.isBlank()) ? reason.trim() : null;

        fine.setStatus(FineStatus.WAIVED);
        fine.setSettledDate(LocalDate.now(clock));
        fine.setWaiverReason(normalizedReason);

        Fine savedFine = fineRepository.save(fine);
        return fineMapper.toResponse(savedFine);
    }
}
