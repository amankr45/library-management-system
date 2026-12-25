package com.aman.LibraryManagementSystem.service.impl;

import com.aman.LibraryManagementSystem.config.FineProperties;
import com.aman.LibraryManagementSystem.dto.request.MemberRequest;
import com.aman.LibraryManagementSystem.dto.response.CursorPageResponse;
import com.aman.LibraryManagementSystem.dto.response.MemberBalanceResponse;
import com.aman.LibraryManagementSystem.dto.response.MemberResponse;
import com.aman.LibraryManagementSystem.dto.response.PageResponse;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.FineStatus;
import com.aman.LibraryManagementSystem.enums.MemberStatus;
import com.aman.LibraryManagementSystem.exception.ResourceInUseException;
import com.aman.LibraryManagementSystem.exception.member.DuplicateMemberException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotFoundException;
import com.aman.LibraryManagementSystem.mapper.MemberMapper;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.FineRepository;
import com.aman.LibraryManagementSystem.repository.MemberRepository;
import com.aman.LibraryManagementSystem.service.MemberService;
import com.aman.LibraryManagementSystem.util.CursorCodec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MemberServiceImpl implements MemberService {

    private static final BigDecimal ZERO_AMOUNT = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final MemberRepository memberRepository;
    private final BookIssueRepository bookIssueRepository;
    private final FineRepository fineRepository;
    private final FineProperties fineProperties;
    private final MemberMapper memberMapper;
    private final Clock clock;

    public MemberServiceImpl(
            MemberRepository memberRepository,
            BookIssueRepository bookIssueRepository,
            FineRepository fineRepository,
            FineProperties fineProperties,
            MemberMapper memberMapper,
            Clock clock) {
        this.memberRepository = memberRepository;
        this.bookIssueRepository = bookIssueRepository;
        this.fineRepository = fineRepository;
        this.fineProperties = fineProperties;
        this.memberMapper = memberMapper;
        this.clock = clock;
    }

    @Override
    public MemberResponse createMember(MemberRequest request) {
        if (memberRepository.existsByEmail(request.getEmail())) {
            throw new DuplicateMemberException(request.getEmail());
        }

        Member member = memberMapper.toEntity(request);
        member.setStatus(MemberStatus.ACTIVE);
        Member savedMember = memberRepository.save(member);

        return memberMapper.toResponse(savedMember);
    }

    @Override
    public MemberResponse getMemberById(Long id) {
        Member member =
                memberRepository.findById(id).orElseThrow(() -> new MemberNotFoundException(id));
        return memberMapper.toResponse(member);
    }

    @Override
    @Transactional(readOnly = true)
    public MemberBalanceResponse getMemberBalance(Long id) {
        if (!memberRepository.existsById(id)) {
            throw new MemberNotFoundException(id);
        }

        BigDecimal rawUnpaidBalance = fineRepository.sumUnpaidAmountByMemberId(id);
        BigDecimal unpaidBalance =
                rawUnpaidBalance != null
                        ? rawUnpaidBalance.setScale(2, RoundingMode.HALF_UP)
                        : ZERO_AMOUNT;
        long unpaidFineCount = fineRepository.countByMemberIdAndStatus(id, FineStatus.UNPAID);
        long overdueLoanCount =
                bookIssueRepository.countOverdueByMemberId(id, LocalDate.now(clock));

        BigDecimal rawThreshold = fineProperties.getMaxUnpaidBalance();
        BigDecimal maxUnpaidBalance =
                rawThreshold != null ? rawThreshold.setScale(2, RoundingMode.HALF_UP) : ZERO_AMOUNT;

        boolean checkoutBlocked =
                unpaidBalance.compareTo(maxUnpaidBalance) > 0 || overdueLoanCount > 0;

        return new MemberBalanceResponse(
                id,
                unpaidBalance,
                unpaidFineCount,
                overdueLoanCount,
                maxUnpaidBalance,
                checkoutBlocked);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<MemberResponse> getAllMembers(Pageable pageable) {
        Page<Member> members = memberRepository.findAll(pageable);
        return PageResponse.from(members, memberMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public CursorPageResponse<MemberResponse> getAllMembers(String cursor, Integer limit) {
        int effectiveLimit = CursorCodec.resolveLimit(limit);
        Long cursorId = cursor == null ? null : CursorCodec.decodeMemberCursor(cursor);

        Pageable fetchLimit = PageRequest.of(0, effectiveLimit + 1);
        List<Member> fetched =
                cursorId == null
                        ? memberRepository.findFirstPage(fetchLimit)
                        : memberRepository.findNextPage(cursorId, fetchLimit);

        boolean hasNext = fetched.size() > effectiveLimit;
        List<Member> pageItems = hasNext ? fetched.subList(0, effectiveLimit) : fetched;
        List<MemberResponse> content = pageItems.stream().map(memberMapper::toResponse).toList();

        String nextCursor = null;
        if (hasNext && !pageItems.isEmpty()) {
            Member lastItem = pageItems.get(pageItems.size() - 1);
            nextCursor = CursorCodec.encodeMemberCursor(lastItem.getId());
        }

        return new CursorPageResponse<>(content, content.size(), hasNext, nextCursor);
    }

    @Override
    public MemberResponse updateMember(Long id, MemberRequest request) {
        Member member =
                memberRepository.findById(id).orElseThrow(() -> new MemberNotFoundException(id));

        if (!member.getEmail().equals(request.getEmail())
                && memberRepository.existsByEmail(request.getEmail())) {
            throw new DuplicateMemberException(request.getEmail());
        }

        memberMapper.updateEntity(request, member);
        Member updatedMember = memberRepository.save(member);

        return memberMapper.toResponse(updatedMember);
    }

    @Override
    public MemberResponse updateMemberStatus(Long id, MemberStatus status) {
        Member member =
                memberRepository.findById(id).orElseThrow(() -> new MemberNotFoundException(id));

        member.setStatus(status);
        Member updatedMember = memberRepository.save(member);

        return memberMapper.toResponse(updatedMember);
    }

    @Override
    public void deleteMember(Long id) {
        if (!memberRepository.existsById(id)) {
            throw new MemberNotFoundException(id);
        }
        if (bookIssueRepository.existsByMemberId(id)) {
            throw new ResourceInUseException(
                    "Cannot delete member with id "
                            + id
                            + " because they have existing issue records.");
        }
        memberRepository.deleteById(id);
    }
}
