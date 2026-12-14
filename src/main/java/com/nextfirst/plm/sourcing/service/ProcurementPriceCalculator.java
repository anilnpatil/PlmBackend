package com.nextfirst.plm.sourcing.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class ProcurementPriceCalculator {
    private ProcurementPriceCalculator() {
    }

    public static BigDecimal calculateFinalPrice(BigDecimal negotiationUnitPrice, BigDecimal quantity) {
        return negotiationUnitPrice == null
                ? null
                : negotiationUnitPrice.multiply(quantity).setScale(2, RoundingMode.HALF_UP);
    }
}
