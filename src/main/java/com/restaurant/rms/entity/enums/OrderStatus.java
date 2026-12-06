package com.restaurant.rms.entity.enums;

import java.util.EnumSet;
import java.util.Set;

/**
 * Full lifecycle of an Order from placement to settlement.
 *
 * <p>The enum owns its own transition rules (a lightweight State pattern):
 * each constant knows which statuses may follow it. Services ask the
 * status instead of re-implementing the state machine in a switch.</p>
 */
public enum OrderStatus {
    /** Order received but not yet acknowledged by staff. */
    PENDING,
    /** Order acknowledged and accepted by kitchen. */
    CONFIRMED,
    /** Kitchen is actively working on the order. */
    PREPARING,
    /** All items are ready for pickup or serving. */
    READY,
    /** Food has been delivered to the table. */
    SERVED,
    /** Order was cancelled before completion. */
    CANCELLED,
    /** Order fully served and payment collected. */
    COMPLETED;

    /**
     * @return the statuses this status may move to; empty for terminal statuses
     */
    public Set<OrderStatus> allowedNextStatuses() {
        return switch (this) {
            case PENDING   -> EnumSet.of(CONFIRMED, CANCELLED);
            case CONFIRMED -> EnumSet.of(PREPARING, CANCELLED);
            case PREPARING -> EnumSet.of(READY, CANCELLED);
            case READY     -> EnumSet.of(SERVED, CANCELLED);
            case SERVED    -> EnumSet.of(COMPLETED, CANCELLED);
            case CANCELLED, COMPLETED -> EnumSet.noneOf(OrderStatus.class);
        };
    }

    /** @return {@code true} if moving from this status to {@code target} is legal */
    public boolean canTransitionTo(OrderStatus target) {
        return target != null && allowedNextStatuses().contains(target);
    }

    /** @return {@code true} once the order can no longer change (COMPLETED or CANCELLED) */
    public boolean isTerminal() {
        return this == COMPLETED || this == CANCELLED;
    }

    /** @return {@code true} while items may still be added to or removed from the order */
    public boolean isEditable() {
        return this == PENDING || this == CONFIRMED;
    }

    /**
     * @return {@code true} if the kitchen has accepted the order, so cancelling it
     *         must give the reserved ingredients back to the inventory
     */
    public boolean isAcceptedByKitchen() {
        return this == CONFIRMED || this == PREPARING || this == READY || this == SERVED;
    }
}
