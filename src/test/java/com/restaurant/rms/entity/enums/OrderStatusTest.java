package com.restaurant.rms.entity.enums;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("OrderStatus state machine")
class OrderStatusTest {

    @ParameterizedTest(name = "{0} -> {1} is allowed")
    @CsvSource({
            "PENDING,   CONFIRMED",
            "CONFIRMED, PREPARING",
            "PREPARING, READY",
            "READY,     SERVED",
            "SERVED,    COMPLETED"
    })
    void forwardTransitionsAreAllowed(OrderStatus from, OrderStatus to) {
        assertThat(from.canTransitionTo(to)).isTrue();
    }

    @ParameterizedTest(name = "{0} can be cancelled")
    @EnumSource(value = OrderStatus.class, names = {"PENDING", "CONFIRMED", "PREPARING", "READY", "SERVED"})
    void everyActiveStatusCanBeCancelled(OrderStatus from) {
        assertThat(from.canTransitionTo(OrderStatus.CANCELLED)).isTrue();
    }

    @ParameterizedTest(name = "{0} -> {1} is rejected")
    @CsvSource({
            "PENDING,   READY",
            "CONFIRMED, PENDING",
            "SERVED,    PREPARING",
            "PENDING,   COMPLETED"
    })
    void skippingOrGoingBackIsRejected(OrderStatus from, OrderStatus to) {
        assertThat(from.canTransitionTo(to)).isFalse();
    }

    @ParameterizedTest(name = "{0} is terminal")
    @EnumSource(value = OrderStatus.class, names = {"COMPLETED", "CANCELLED"})
    void terminalStatusesAllowNoTransition(OrderStatus status) {
        assertThat(status.isTerminal()).isTrue();
        assertThat(status.allowedNextStatuses()).isEmpty();
    }

    @Test
    void nullTargetIsRejected() {
        assertThat(OrderStatus.PENDING.canTransitionTo(null)).isFalse();
    }

    @Test
    void onlyPendingAndConfirmedOrdersAreEditable() {
        assertThat(OrderStatus.PENDING.isEditable()).isTrue();
        assertThat(OrderStatus.CONFIRMED.isEditable()).isTrue();
        assertThat(OrderStatus.PREPARING.isEditable()).isFalse();
        assertThat(OrderStatus.COMPLETED.isEditable()).isFalse();
    }

    @Test
    void kitchenAcceptanceStartsAtConfirmed() {
        assertThat(OrderStatus.PENDING.isAcceptedByKitchen()).isFalse();
        assertThat(OrderStatus.CONFIRMED.isAcceptedByKitchen()).isTrue();
        assertThat(OrderStatus.SERVED.isAcceptedByKitchen()).isTrue();
        assertThat(OrderStatus.CANCELLED.isAcceptedByKitchen()).isFalse();
    }
}
