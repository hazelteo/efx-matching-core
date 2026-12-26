package com.kestrelfx.core;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Builds synthetic cross prices from two legs that share a common currency.
 *
 * <p>Example: EUR/SGD = EUR/USD x USD/SGD.
 * <ul>
 *   <li>synthetic bid = EUR/USD bid x USD/SGD bid</li>
 *   <li>synthetic ask = EUR/USD ask x USD/SGD ask</li>
 * </ul>
 *
 * <p>Synthetic crosses are recomputed every time either leg ticks, so this calculator sits on the
 * pricing hot path. The hot-path entry point {@link #calculate(long, long, long, long, long[])}
 * works entirely in primitive fixed-point {@code long} prices (scale {@link FixedPoint#PRICE_SCALE})
 * and writes into a caller-owned array, so it performs no heap allocation.
 */
public final class SyntheticCrossCalculator {

    /** Decimal places published for synthetic cross prices. */
    public static final int CROSS_SCALE = 6;

    /** Index of the synthetic bid in the output array of the fixed-point API. */
    public static final int BID = 0;

    /** Index of the synthetic ask in the output array of the fixed-point API. */
    public static final int ASK = 1;

    private final String crossSymbol;

    public SyntheticCrossCalculator(String crossSymbol, String baseLegSymbol, String termsLegSymbol) {
        this.crossSymbol = crossSymbol;
    }

    public static SyntheticCrossCalculator eurSgd() {
        return new SyntheticCrossCalculator("EUR/SGD", "EUR/USD", "USD/SGD");
    }

    public String crossSymbol() {
        return crossSymbol;
    }

    /**
     * Hot-path synthetic cross calculation in fixed-point arithmetic. Allocation-free.
     *
     * @param out caller-owned array of length &gt;= 2; receives bid at {@link #BID} and ask at {@link #ASK}
     */
    public void calculate(long baseBid, long baseAsk, long termsBid, long termsAsk, long[] out) {
        if (baseBid <= 0 || baseAsk <= 0 || termsBid <= 0 || termsAsk <= 0) {
            throw new IllegalArgumentException("leg prices must be positive");
        }
        if (baseBid > baseAsk || termsBid > termsAsk) {
            throw new IllegalArgumentException("leg bid must not exceed leg ask");
        }
        out[BID] = FixedPoint.multiplyPrices(baseBid, termsBid);
        out[ASK] = FixedPoint.multiplyPrices(baseAsk, termsAsk);
    }

    /**
     * Decimal convenience overload for configuration, reporting and tests. Allocates and must not be
     * called from the matching thread.
     *
     * @return {@code [bid, ask]} of the synthetic cross
     */
    public BigDecimal[] calculate(BigDecimal baseBid, BigDecimal baseAsk, BigDecimal termsBid, BigDecimal termsAsk) {
        long[] out = new long[2];
        calculate(toScaled(baseBid), toScaled(baseAsk), toScaled(termsBid), toScaled(termsAsk), out);
        return new BigDecimal[] {fromScaled(out[BID]), fromScaled(out[ASK])};
    }

    /** Mid price of the synthetic cross, derived from the synthetic bid and ask. */
    public BigDecimal mid(BigDecimal[] cross) {
        return cross[0].add(cross[1]).divide(BigDecimal.valueOf(2), CROSS_SCALE, RoundingMode.HALF_EVEN);
    }

    private static long toScaled(BigDecimal price) {
        return price.movePointRight(FixedPoint.PRICE_DECIMALS).setScale(0, RoundingMode.HALF_EVEN).longValueExact();
    }

    private static BigDecimal fromScaled(long price) {
        return BigDecimal.valueOf(price, FixedPoint.PRICE_DECIMALS).setScale(CROSS_SCALE, RoundingMode.HALF_EVEN);
    }
}
