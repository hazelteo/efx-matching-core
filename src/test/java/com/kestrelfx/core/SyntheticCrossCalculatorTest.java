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

    @Test
    void fixedPointHotPathMatchesDecimalResult() {
        long[] out = new long[2];
        calculator.calculate(
                FixedPoint.parse("1.08420"), FixedPoint.parse("1.08430"),
                FixedPoint.parse("1.34500"), FixedPoint.parse("1.34520"), out);

        assertEquals(FixedPoint.parse("1.458249"), out[SyntheticCrossCalculator.BID]);
        assertEquals(FixedPoint.parse("1.45860036"), out[SyntheticCrossCalculator.ASK]);
    }

    @Test
    void fixedPointHotPathReusesCallerOwnedOutput() {
        long[] out = new long[2];
        for (int i = 0; i < 1_000; i++) {
            long skew = i * 10L; // walk the EUR/USD bid up by 0.0000001 per tick
            calculator.calculate(
                    FixedPoint.parse("1.08420") + skew, FixedPoint.parse("1.08430") + skew,
                    FixedPoint.parse("1.34500"), FixedPoint.parse("1.34520"), out);
            assertEquals(FixedPoint.multiplyPrices(FixedPoint.parse("1.08420") + skew, FixedPoint.parse("1.34500")),
                    out[SyntheticCrossCalculator.BID]);
        }
    }

    @Test
    void fixedPointHotPathRejectsCrossedLeg() {
        long[] out = new long[2];
        assertThrows(IllegalArgumentException.class, () -> calculator.calculate(
                FixedPoint.parse("1.08440"), FixedPoint.parse("1.08430"),
                FixedPoint.parse("1.34500"), FixedPoint.parse("1.34520"), out));
    }
}
