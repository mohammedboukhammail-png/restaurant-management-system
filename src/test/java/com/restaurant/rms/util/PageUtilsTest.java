package com.restaurant.rms.util;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class PageUtilsTest {

    private final List<Integer> numbers = IntStream.rangeClosed(1, 25).boxed().toList();

    @Test
    void returnsTheRequestedSlice() {
        Page<Integer> page = PageUtils.paginate(numbers, PageRequest.of(1, 10));

        assertThat(page.getContent()).containsExactly(11, 12, 13, 14, 15, 16, 17, 18, 19, 20);
        assertThat(page.getTotalElements()).isEqualTo(25);
        assertThat(page.getTotalPages()).isEqualTo(3);
    }

    @Test
    void lastPageIsShorter() {
        assertThat(PageUtils.paginate(numbers, PageRequest.of(2, 10)).getContent())
                .containsExactly(21, 22, 23, 24, 25);
    }

    @Test
    void pageAfterTheEndIsEmpty() {
        Page<Integer> page = PageUtils.paginate(numbers, PageRequest.of(5, 10));

        assertThat(page.getContent()).isEmpty();
        assertThat(page.getTotalElements()).isEqualTo(25);
    }

    @Test
    void unpagedReturnsEverything() {
        assertThat(PageUtils.paginate(numbers, Pageable.unpaged()).getContent()).hasSize(25);
    }
}
