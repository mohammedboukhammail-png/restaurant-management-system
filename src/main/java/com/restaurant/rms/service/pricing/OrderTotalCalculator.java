package com.restaurant.rms.service.pricing;

import com.restaurant.rms.entity.OrderItem;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;

/**
 * Computes the tax-inclusive total of a list of order items using the
 * configured {@link TaxPolicy} (context of the Strategy pattern).
 */
public class OrderTotalCalculator {

    private final TaxPolicy taxPolicy;

    public OrderTotalCalculator(TaxPolicy taxPolicy) {
        this.taxPolicy = taxPolicy;
    }

    public BigDecimal subtotal(Collection<OrderItem> items) {
        return items.stream()
                .map(OrderItem::getLineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal total(Collection<OrderItem> items) {
        BigDecimal subtotal = subtotal(items);
        return subtotal.add(taxPolicy.taxOn(subtotal)).setScale(2, RoundingMode.HALF_UP);
    }
}
