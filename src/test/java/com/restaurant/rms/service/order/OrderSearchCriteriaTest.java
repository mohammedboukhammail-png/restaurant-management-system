package com.restaurant.rms.service.order;

import com.restaurant.rms.entity.Order;
import com.restaurant.rms.entity.enums.OrderStatus;
import com.restaurant.rms.util.TestDataFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class OrderSearchCriteriaTest {

    private Order order;

    @BeforeEach
    void setUp() {
        order = TestDataFactory.order(1L, TestDataFactory.availableTable(3L),
                TestDataFactory.waiter(5L, "waiter1"), OrderStatus.PREPARING);
        order.setCreatedAt(LocalDateTime.of(2026, 12, 6, 19, 30));
    }

    @Test
    void emptyCriteriaMatchesEverything() {
        assertThat(OrderSearchCriteria.any().test(order)).isTrue();
    }

    @Test
    void filtersOnStatusTableAndWaiter() {
        assertThat(new OrderSearchCriteria(OrderStatus.PREPARING, null, null, 3L, 5L).test(order)).isTrue();
        assertThat(new OrderSearchCriteria(OrderStatus.READY, null, null, null, null).test(order)).isFalse();
        assertThat(new OrderSearchCriteria(null, null, null, 4L, null).test(order)).isFalse();
        assertThat(new OrderSearchCriteria(null, null, null, null, 6L).test(order)).isFalse();
    }

    @Test
    void dateRangeIsInclusive() {
        LocalDate day = LocalDate.of(2026, 12, 6);

        assertThat(new OrderSearchCriteria(null, day, day, null, null).test(order)).isTrue();
        assertThat(new OrderSearchCriteria(null, day.plusDays(1), null, null, null).test(order)).isFalse();
        assertThat(new OrderSearchCriteria(null, null, day.minusDays(1), null, null).test(order)).isFalse();
    }

    @Test
    void takeawayOrderDoesNotMatchATableFilter() {
        order.setTable(null);

        assertThat(new OrderSearchCriteria(null, null, null, 3L, null).test(order)).isFalse();
    }
}
