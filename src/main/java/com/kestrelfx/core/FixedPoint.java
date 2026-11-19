package com.kestrelfx.core;

/**
 * Fixed-point helpers for FX prices.
 *
 * <p>Prices are {@code long} values scaled by {@link #PRICE_SCALE} (8 decimal places).
 * This class is allocation-free and safe to call from the matching thread.
 */
public final class FixedPoint {

    /** Number of decimal places represented by a scaled price. */
    public static final int PRICE_DECIMALS = 8;

    /** Scale factor applied to prices (1e8). */
    public static final long PRICE_SCALE = 100_000_000L;

    /** One pip for non-JPY currency pairs (0.0001), in scaled units. */
    public static final long PIP = PRICE_SCALE / 10_000L;

    private FixedPoint() {
    }

    /**
     * Multiplies two scaled prices and returns a scaled price, rounded half-even.
     *
     * @throws ArithmeticException if the intermediate product overflows 128 bits worth of guard checks
     */
    public static long multiplyPrices(long a, long b) {
        if (a < 0 || b < 0) {
            throw new IllegalArgumentException("prices must be non-negative");
        }
        long high = Math.multiplyHigh(a, b);
        long low = a * b;
        if (high >= PRICE_SCALE) {
            throw new ArithmeticException("price product overflow");
        }
        return divideUnsigned128ByScaleHalfEven(high, low);
    }

    /**
     * Converts a decimal price string (e.g. "1.08425") to a scaled long. Intended for configuration
     * and tests only; it allocates and must not be called on the hot path.
     */
    public static long parse(String decimal) {
        java.math.BigDecimal bd = new java.math.BigDecimal(decimal);
        return bd.movePointRight(PRICE_DECIMALS).setScale(0, java.math.RoundingMode.UNNECESSARY).longValueExact();
    }

    private static long divideUnsigned128ByScaleHalfEven(long high, long low) {
        // PRICE_SCALE is 1e8, so the 128-bit dividend divided by it fits in a long for supported prices.
        // Perform the division with BigInteger-free shift-free long arithmetic via double-word division.
        long quotient = 0;
        long remainder = 0;
        for (int bit = 127; bit >= 0; bit--) {
            long bitValue = bit >= 64 ? (high >>> (bit - 64)) & 1L : (low >>> bit) & 1L;
            remainder = (remainder << 1) | bitValue;
            if (Long.compareUnsigned(remainder, PRICE_SCALE) >= 0) {
                remainder -= PRICE_SCALE;
                if (bit < 64) {
                    quotient |= 1L << bit;
                } else {
                    throw new ArithmeticException("price product overflow");
                }
            }
        }
        long twiceRemainder = remainder * 2;
        if (twiceRemainder > PRICE_SCALE || (twiceRemainder == PRICE_SCALE && (quotient & 1L) == 1L)) {
            quotient++;
        }
        return quotient;
    }
}
