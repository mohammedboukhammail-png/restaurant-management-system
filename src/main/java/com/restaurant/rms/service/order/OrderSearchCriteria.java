package com.restaurant.rms.service.order;

import com.restaurant.rms.entity.Order;
import com.restaurant.rms.entity.enums.OrderStatus;

import java.time.LocalDate;
import java.util.function.Predicate;

/**
 * Filter used by the order list screen and API (Specification-style object).
 *
 * <p>Replaces a chain of five lambdas inside {@code OrderServiceImpl.findAll}.
 * Every field is optional: {@code null} means "do not filter on this".</p>
 */
public record OrderSearchCriteria(OrderStatus status,
                                  LocalDate from,
                                  LocalDate to,
                                  Long tableId,
                                  Long waiterId) implements Predicate<Order> {

    public static OrderSearchCriteria any() {
        return new OrderSearchCriteria(null, null, null, null, null);
    }

    @Override
    public boolean test(Order order) {
        return matchesStatus(order) && matchesTable(order) && matchesWaiter(order) && matchesDates(order);
    }

    private boolean matchesStatus(Order order) {
        return status == null || order.getStatus() == status;
    }

    private boolean matchesTable(Order order) {
        return tableId == null || (order.getTable() != null && tableId.equals(order.getTable().getId()));
    }

    private boolean matchesWaiter(Order order) {
        return waiterId == null || (order.getWaiter() != null && waiterId.equals(order.getWaiter().getId()));
    }

    private boolean matchesDates(Order order) {
        if (from == null && to == null) {
            return true;
        }
        if (order.getCreatedAt() == null) {
            return false;
        }
        LocalDate created = order.getCreatedAt().toLocalDate();
        return (from == null || !created.isBefore(from)) && (to == null || !created.isAfter(to));
    }
}
