package com.kestrelfx.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.Map;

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
 * pricing hot path.
 *
 * <p>TODO(perf): this implementation multiplies {@link BigDecimal} values and builds a temporary
 * {@link HashMap} of leg prices on every call. Both allocate on the hot path and show up as GC
 * pressure during the LD4/NY4 overlap. Tracked as KFX-118.
 */
public final class SyntheticCrossCalculator {

    /** Decimal places published for synthetic cross prices. */
    public static final int CROSS_SCALE = 6;

    private final String crossSymbol;
    private final String baseLegSymbol;
    private final String termsLegSymbol;

    public SyntheticCrossCalculator(String crossSymbol, String baseLegSymbol, String termsLegSymbol) {
        this.crossSymbol = crossSymbol;
        this.baseLegSymbol = baseLegSymbol;
        this.termsLegSymbol = termsLegSymbol;
    }

    public static SyntheticCrossCalculator eurSgd() {
        return new SyntheticCrossCalculator("EUR/SGD", "EUR/USD", "USD/SGD");
    }

    public String crossSymbol() {
        return crossSymbol;
    }

    /**
     * Computes the synthetic cross quote.
     *
     * @return {@code [bid, ask]} of the synthetic cross
     */
    public BigDecimal[] calculate(BigDecimal baseBid, BigDecimal baseAsk, BigDecimal termsBid, BigDecimal termsAsk) {
        if (baseBid.signum() <= 0 || baseAsk.signum() <= 0 || termsBid.signum() <= 0 || termsAsk.signum() <= 0) {
            throw new IllegalArgumentException("leg prices must be positive");
        }
        if (baseBid.compareTo(baseAsk) > 0 || termsBid.compareTo(termsAsk) > 0) {
            throw new IllegalArgumentException("leg bid must not exceed leg ask");
        }

        // Snapshot of the legs used for this calculation, kept for the pricing trace.
        Map<String, BigDecimal> legs = new HashMap<>();
        legs.put(baseLegSymbol + ".bid", baseBid);
        legs.put(baseLegSymbol + ".ask", baseAsk);
        legs.put(termsLegSymbol + ".bid", termsBid);
        legs.put(termsLegSymbol + ".ask", termsAsk);

        BigDecimal bid = legs.get(baseLegSymbol + ".bid")
                .multiply(legs.get(termsLegSymbol + ".bid"))
                .setScale(CROSS_SCALE, RoundingMode.HALF_EVEN);
        BigDecimal ask = legs.get(baseLegSymbol + ".ask")
                .multiply(legs.get(termsLegSymbol + ".ask"))
                .setScale(CROSS_SCALE, RoundingMode.HALF_EVEN);
        return new BigDecimal[] {bid, ask};
    }

    /** Mid price of the synthetic cross, derived from the synthetic bid and ask. */
    public BigDecimal mid(BigDecimal[] cross) {
        return cross[0].add(cross[1]).divide(BigDecimal.valueOf(2), CROSS_SCALE, RoundingMode.HALF_EVEN);
    }
}
