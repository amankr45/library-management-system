package com.aman.LibraryManagementSystem.dto.response;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class PageResponseTest {

    @Test
    void shouldCreatePageResponseFromPageAndPreMappedContent() {
        Page<Integer> page = new PageImpl<>(List.of(1, 2), PageRequest.of(1, 2), 5);
        List<String> content = List.of("item-1", "item-2");

        PageResponse<String> response = PageResponse.from(page, content);

        assertEquals(content, response.getContent());
        assertEquals(1, response.getPage());
        assertEquals(2, response.getSize());
        assertEquals(5L, response.getTotalElements());
        assertEquals(3, response.getTotalPages());
        assertFalse(response.isFirst());
        assertFalse(response.isLast());
    }

    @Test
    void shouldCreatePageResponseFromPageAndMapperFunction() {
        Page<Integer> page = new PageImpl<>(List.of(10, 20), PageRequest.of(0, 2), 2);

        PageResponse<String> response = PageResponse.from(page, value -> "num-" + value);

        assertEquals(List.of("num-10", "num-20"), response.getContent());
        assertEquals(0, response.getPage());
        assertEquals(2, response.getSize());
        assertEquals(2L, response.getTotalElements());
        assertEquals(1, response.getTotalPages());
        assertTrue(response.isFirst());
        assertTrue(response.isLast());
    }
}
