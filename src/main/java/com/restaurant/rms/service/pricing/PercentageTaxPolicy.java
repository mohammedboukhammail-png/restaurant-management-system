package com.restaurant.rms.service.pricing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Flat percentage tax applied to the whole subtotal. */
public final class PercentageTaxPolicy implements TaxPolicy {

    /** The restaurant's current rule: 10% on every order. */
    public static final PercentageTaxPolicy STANDARD = new PercentageTaxPolicy(new BigDecimal("0.10"));

    private static final int MONEY_SCALE = 2;

    private final BigDecimal rate;

    public PercentageTaxPolicy(BigDecimal rate) {
        Objects.requireNonNull(rate, "rate");
        if (rate.signum() < 0) {
            throw new IllegalArgumentException("Tax rate cannot be negative: " + rate);
        }
        this.rate = rate;
    }

    @Override
    public BigDecimal taxOn(BigDecimal subtotal) {
        return subtotal.multiply(rate).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal subtotalOf(BigDecimal total) {
        return total.divide(BigDecimal.ONE.add(rate), MONEY_SCALE, RoundingMode.HALF_UP);
    }

    public BigDecimal rate() {
        return rate;
    }
}
