package com.kestrelfx.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class SyntheticCrossCalculatorTest {

    private final SyntheticCrossCalculator calculator = SyntheticCrossCalculator.eurSgd();

    @Test
    void computesEurSgdFromEurUsdAndUsdSgd() {
        BigDecimal[] cross = calculator.calculate(
                new BigDecimal("1.08420"), new BigDecimal("1.08430"),
                new BigDecimal("1.34500"), new BigDecimal("1.34520"));

        // 1.08420 * 1.34500 = 1.45824900 -> 1.458249
        assertEquals(new BigDecimal("1.458249"), cross[0]);
        // 1.08430 * 1.34520 = 1.45860036 -> 1.458600
        assertEquals(new BigDecimal("1.458600"), cross[1]);
    }

    @Test
    void roundsHalfEvenToSixDecimals() {
        BigDecimal[] cross = calculator.calculate(
                new BigDecimal("1.0000005"), new BigDecimal("1.0000015"),
                new BigDecimal("1.0000000"), new BigDecimal("1.0000000"));
        assertEquals(new BigDecimal("1.000000"), cross[0]); // 1.0000005 -> even neighbour 1.000000
        assertEquals(new BigDecimal("1.000002"), cross[1]); // 1.0000015 -> even neighbour 1.000002
    }

    @Test
    void midIsAverageOfSyntheticBidAndAsk() {
        BigDecimal[] cross = calculator.calculate(
                new BigDecimal("1.08420"), new BigDecimal("1.08430"),
                new BigDecimal("1.34500"), new BigDecimal("1.34520"));
        assertEquals(new BigDecimal("1.458424"), calculator.mid(cross));
    }

    @Test
    void rejectsCrossedLeg() {
        assertThrows(IllegalArgumentException.class, () -> calculator.calculate(
                new BigDecimal("1.08440"), new BigDecimal("1.08430"),
                new BigDecimal("1.34500"), new BigDecimal("1.34520")));
    }

    @Test
    void symbolIsEurSgd() {
        assertEquals("EUR/SGD", calculator.crossSymbol());
    }
}
