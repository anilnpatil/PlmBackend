package com.nextfirst.plm.sourcing.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class ProcurementPriceCalculatorTest {
    @Test
    void calculatesFinalPriceFromNegotiatedUnitPriceAndQuantity() {
        assertEquals(new BigDecimal("30.85"), ProcurementPriceCalculator.calculateFinalPrice(
                new BigDecimal("12.34"), new BigDecimal("2.5")));
    }

    @Test
    void roundsFinalPriceToTwoDecimalPlaces() {
        assertEquals(new BigDecimal("1.01"), ProcurementPriceCalculator.calculateFinalPrice(
                new BigDecimal("0.335"), new BigDecimal("3")));
    }

    @Test
    void leavesFinalPriceEmptyWithoutNegotiatedUnitPrice() {
        assertNull(ProcurementPriceCalculator.calculateFinalPrice(null, new BigDecimal("3")));
    }
}
