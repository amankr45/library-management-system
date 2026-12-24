package com.aman.LibraryManagementSystem.util;

import static org.junit.jupiter.api.Assertions.*;

import com.aman.LibraryManagementSystem.exception.pagination.InvalidCursorException;
import com.aman.LibraryManagementSystem.exception.pagination.InvalidPaginationParameterException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class CursorCodecTest {

    @Test
    void shouldRoundTripBookIssueCursor() {
        LocalDate date = LocalDate.of(2026, 8, 13);
        Long id = 42L;

        String token = CursorCodec.encodeBookIssueCursor(date, id);
        CursorCodec.BookIssueCursor decoded = CursorCodec.decodeBookIssueCursor(token);

        assertEquals(date, decoded.issueDate());
        assertEquals(id, decoded.id());
        assertFalse(token.contains("="));
        assertFalse(token.contains("+"));
        assertFalse(token.contains("/"));
    }

    @Test
    void shouldRoundTripMemberCursor() {
        Long id = 99L;

        String token = CursorCodec.encodeMemberCursor(id);
        Long decoded = CursorCodec.decodeMemberCursor(token);

        assertEquals(id, decoded);
        assertFalse(token.contains("="));
    }

    @Test
    void shouldRejectMemberCursorWhenDecodingBookIssueCursor() {
        String memberToken = CursorCodec.encodeMemberCursor(10L);

        assertThrows(
                InvalidCursorException.class, () -> CursorCodec.decodeBookIssueCursor(memberToken));
    }

    @Test
    void shouldRejectBookIssueCursorWhenDecodingMemberCursor() {
        String issueToken = CursorCodec.encodeBookIssueCursor(LocalDate.of(2026, 8, 13), 10L);

        assertThrows(
                InvalidCursorException.class, () -> CursorCodec.decodeMemberCursor(issueToken));
    }

    @Test
    void shouldRejectBlankAndMalformedCursors() {
        assertThrows(InvalidCursorException.class, () -> CursorCodec.decodeBookIssueCursor(""));
        assertThrows(InvalidCursorException.class, () -> CursorCodec.decodeBookIssueCursor("   "));
        assertThrows(
                InvalidCursorException.class,
                () -> CursorCodec.decodeBookIssueCursor("not!valid@base64"));
        assertThrows(InvalidCursorException.class, () -> CursorCodec.decodeMemberCursor(""));
        assertThrows(
                InvalidCursorException.class,
                () -> CursorCodec.decodeMemberCursor("not!valid@base64"));

        String badDate =
                Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString("bi:2026-99-99:1".getBytes(StandardCharsets.UTF_8));
        assertThrows(
                InvalidCursorException.class, () -> CursorCodec.decodeBookIssueCursor(badDate));

        String nonPositiveId =
                Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString("bi:2026-08-13:0".getBytes(StandardCharsets.UTF_8));
        assertThrows(
                InvalidCursorException.class,
                () -> CursorCodec.decodeBookIssueCursor(nonPositiveId));

        String negativeMemberId =
                Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString("m:-5".getBytes(StandardCharsets.UTF_8));
        assertThrows(
                InvalidCursorException.class,
                () -> CursorCodec.decodeMemberCursor(negativeMemberId));

        String extraSegments =
                Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString("bi:2026-08-13:1:extra".getBytes(StandardCharsets.UTF_8));
        assertThrows(
                InvalidCursorException.class,
                () -> CursorCodec.decodeBookIssueCursor(extraSegments));

        String oversized = "a".repeat(300);
        assertThrows(InvalidCursorException.class, () -> CursorCodec.decodeMemberCursor(oversized));
    }

    @Test
    void shouldResolveLimitWithDefaultAndHardUpperBound() {
        assertEquals(CursorCodec.DEFAULT_LIMIT, CursorCodec.resolveLimit(null));
        assertEquals(1, CursorCodec.resolveLimit(1));
        assertEquals(50, CursorCodec.resolveLimit(50));
        assertEquals(CursorCodec.MAX_LIMIT, CursorCodec.resolveLimit(100));
        assertEquals(CursorCodec.MAX_LIMIT, CursorCodec.resolveLimit(500));

        assertThrows(InvalidPaginationParameterException.class, () -> CursorCodec.resolveLimit(0));
        assertThrows(
                InvalidPaginationParameterException.class, () -> CursorCodec.resolveLimit(-10));
    }
}
