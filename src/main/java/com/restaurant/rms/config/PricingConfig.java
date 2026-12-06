package com.restaurant.rms.config;

import com.restaurant.rms.service.pricing.OrderTotalCalculator;
import com.restaurant.rms.service.pricing.PercentageTaxPolicy;
import com.restaurant.rms.service.pricing.TaxPolicy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the pricing strategy used by the order workflow. */
@Configuration
public class PricingConfig {

    @Bean
    public TaxPolicy taxPolicy() {
        return PercentageTaxPolicy.STANDARD;
    }

    @Bean
    public OrderTotalCalculator orderTotalCalculator(TaxPolicy taxPolicy) {
        return new OrderTotalCalculator(taxPolicy);
    }
}
