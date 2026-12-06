package com.restaurant.rms.service.pricing;

import java.math.BigDecimal;

/**
 * Strategy for computing the tax of an order.
 *
 * <p>The tax rule used to be a hard-coded {@code 0.10} in the order service
 * and a hard-coded {@code 1.10} in {@code OrderResponse}. Hiding it behind an
 * interface keeps both places consistent and lets a new rule (another rate,
 * tax-free takeaway, ...) be added without touching the callers (Open/Closed).</p>
 */
public interface TaxPolicy {

    /** @return the tax due on a pre-tax {@code subtotal}, rounded to cents */
    BigDecimal taxOn(BigDecimal subtotal);

    /** @return the pre-tax subtotal contained in a tax-inclusive {@code total} */
    BigDecimal subtotalOf(BigDecimal total);
}
