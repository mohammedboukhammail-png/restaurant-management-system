package com.restaurant.rms.service.pricing;

import com.restaurant.rms.entity.OrderItem;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Pricing: TaxPolicy and OrderTotalCalculator")
class OrderTotalCalculatorTest {

    private final OrderTotalCalculator calculator = new OrderTotalCalculator(PercentageTaxPolicy.STANDARD);

    @Test
    void totalAddsTenPercentTaxToTheSubtotal() {
        List<OrderItem> items = List.of(item("12.50", 2), item("5.00", 1)); // 30.00

        assertThat(calculator.subtotal(items)).isEqualByComparingTo("30.00");
        assertThat(calculator.total(items)).isEqualByComparingTo("33.00");
    }

    @Test
    void emptyOrderCostsNothing() {
        assertThat(calculator.total(List.of())).isEqualByComparingTo("0.00");
    }

    @Test
    void anotherStrategyCanBePluggedIn() {
        OrderTotalCalculator taxFree = new OrderTotalCalculator(new PercentageTaxPolicy(BigDecimal.ZERO));

        assertThat(taxFree.total(List.of(item("10.00", 3)))).isEqualByComparingTo("30.00");
    }

    @Test
    void subtotalCanBeRecoveredFromATaxInclusiveTotal() {
        TaxPolicy policy = PercentageTaxPolicy.STANDARD;

        assertThat(policy.subtotalOf(new BigDecimal("33.00"))).isEqualByComparingTo("30.00");
        assertThat(policy.taxOn(new BigDecimal("30.00"))).isEqualByComparingTo("3.00");
    }

    @Test
    void negativeRateIsRejected() {
        assertThatThrownBy(() -> new PercentageTaxPolicy(new BigDecimal("-0.01")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static OrderItem item(String unitPrice, int quantity) {
        OrderItem item = new OrderItem();
        item.setUnitPrice(new BigDecimal(unitPrice));
        item.setQuantity(quantity);
        return item;
    }
}
