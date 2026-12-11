package com.kestrelfx.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PreTradeRiskGuardTest {

    private static final long USD = FixedPoint.PRICE_SCALE;

    private PreTradeRiskGuard guard() {
        PreTradeRiskGuard guard = new PreTradeRiskGuard();
        guard.configureClient("BANK-SG-01", new PreTradeRiskGuard.ClientLimits(
                50_000_000,          // max ticket 50M
                50 * FixedPoint.PIP, // max 50 pips from mid
                100_000_000,         // NOP limit 100M
                200_000_000));       // credit limit USD 200M
        return guard;
    }

    @Test
    void acceptsOrderWithinAllLimits() {
        PreTradeRiskGuard guard = guard();
        assertEquals(PreTradeRiskGuard.Result.ACCEPTED, guard.check(
                "BANK-SG-01", Side.BUY, 10_000_000, FixedPoint.parse("1.08425"), FixedPoint.parse("1.08420"), USD));
    }

    @Test
    void rejectsUnknownClient() {
        assertEquals(PreTradeRiskGuard.Result.REJECTED_UNKNOWN_CLIENT, guard().check(
                "UNKNOWN", Side.BUY, 1_000_000, FixedPoint.parse("1.08425"), FixedPoint.parse("1.08420"), USD));
    }

    @Test
    void rejectsFatFingerQuantity() {
        assertEquals(PreTradeRiskGuard.Result.REJECTED_FAT_FINGER_QUANTITY, guard().check(
                "BANK-SG-01", Side.BUY, 80_000_000, FixedPoint.parse("1.08425"), FixedPoint.parse("1.08420"), USD));
    }

    @Test
    void rejectsFatFingerPrice() {
        // 120 pips above mid.
        assertEquals(PreTradeRiskGuard.Result.REJECTED_FAT_FINGER_PRICE, guard().check(
                "BANK-SG-01", Side.BUY, 1_000_000, FixedPoint.parse("1.09620"), FixedPoint.parse("1.08420"), USD));
    }

    @Test
    void rejectsOrderBreachingNetOpenPosition() {
        PreTradeRiskGuard guard = guard();
        guard.onFill("BANK-SG-01", Side.BUY, 45_000_000, FixedPoint.parse("1.08420"), USD);
        guard.onFill("BANK-SG-01", Side.BUY, 45_000_000, FixedPoint.parse("1.08420"), USD);
        assertEquals(90_000_000, guard.netOpenPosition("BANK-SG-01"));

        assertEquals(PreTradeRiskGuard.Result.REJECTED_NOP_LIMIT, guard.check(
                "BANK-SG-01", Side.BUY, 20_000_000, FixedPoint.parse("1.08420"), FixedPoint.parse("1.08420"), USD));
        // Selling reduces NOP and is allowed.
        assertEquals(PreTradeRiskGuard.Result.ACCEPTED, guard.check(
                "BANK-SG-01", Side.SELL, 20_000_000, FixedPoint.parse("1.08420"), FixedPoint.parse("1.08420"), USD));
    }

    @Test
    void rejectsOrderBreachingCounterpartyCredit() {
        PreTradeRiskGuard guard = guard();
        // Round-trip fills: credit usage accumulates while NOP nets back to flat.
        guard.onFill("BANK-SG-01", Side.BUY, 40_000_000, FixedPoint.parse("1.00000"), USD);
        guard.onFill("BANK-SG-01", Side.SELL, 40_000_000, FixedPoint.parse("1.00000"), USD);
        guard.onFill("BANK-SG-01", Side.BUY, 40_000_000, FixedPoint.parse("1.00000"), USD);
        guard.onFill("BANK-SG-01", Side.SELL, 40_000_000, FixedPoint.parse("1.00000"), USD);
        assertEquals(160_000_000, guard.creditUsedUsd("BANK-SG-01"));
        assertEquals(0, guard.netOpenPosition("BANK-SG-01"));

        assertEquals(PreTradeRiskGuard.Result.REJECTED_CREDIT_LIMIT, guard.check(
                "BANK-SG-01", Side.SELL, 45_000_000, FixedPoint.parse("1.00000"), FixedPoint.parse("1.00000"), USD));

        guard.resetCreditUsage("BANK-SG-01");
        assertEquals(PreTradeRiskGuard.Result.ACCEPTED, guard.check(
                "BANK-SG-01", Side.SELL, 45_000_000, FixedPoint.parse("1.00000"), FixedPoint.parse("1.00000"), USD));
    }

    @Test
    void convertsNotionalToUsdForNonUsdQuoteCurrency() {
        // 10M EUR/SGD at 1.4582, USD/SGD 1.3450 -> USD notional = 10M * 1.4582 / 1.3450
        long usdRate = divideScaled(FixedPoint.PRICE_SCALE, FixedPoint.parse("1.34500"));
        long notional = PreTradeRiskGuard.usdNotional(10_000_000, FixedPoint.parse("1.45820"), usdRate);
        assertEquals(10_841_635, notional, 2);
    }

    private static long divideScaled(long scaledOne, long scaledRate) {
        return java.math.BigDecimal.valueOf(scaledOne)
                .multiply(java.math.BigDecimal.valueOf(FixedPoint.PRICE_SCALE))
                .divide(java.math.BigDecimal.valueOf(scaledRate), 0, java.math.RoundingMode.HALF_EVEN)
                .longValueExact();
    }
}
