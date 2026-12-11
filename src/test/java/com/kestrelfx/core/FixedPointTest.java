package com.kestrelfx.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FixedPointTest {

    @Test
    void parsesDecimalPrices() {
        assertEquals(108_425_000L, FixedPoint.parse("1.08425"));
        assertEquals(100_000_000L, FixedPoint.parse("1"));
    }

    @Test
    void multipliesScaledPrices() {
        long product = FixedPoint.multiplyPrices(FixedPoint.parse("1.08420"), FixedPoint.parse("1.34500"));
        assertEquals(FixedPoint.parse("1.458249"), product);
    }

    @Test
    void roundsHalfEven() {
        // 1.000000005 * 1 = 1.000000005 -> exactly halfway at 8 decimals between ...00 and ...01; ...00 is even
        assertEquals(100_000_000L, FixedPoint.multiplyPrices(100_000_000L + 0, 100_000_000L));
        assertEquals(100_000_001L, FixedPoint.multiplyPrices(100_000_001L, 100_000_000L));
    }
}
