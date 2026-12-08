package com.kestrelfx.core;

import java.util.HashMap;
import java.util.Map;

/**
 * Pre-trade risk checks applied to every client order before it reaches the matching logic:
 *
 * <ol>
 *   <li>Fat-finger ticket limit: maximum order quantity and maximum price deviation from the reference mid.</li>
 *   <li>Net Open Position (NOP) limit per client.</li>
 *   <li>Counterparty credit limit per client, measured in USD notional.</li>
 * </ol>
 *
 * <p>Prices are fixed-point longs scaled by {@link FixedPoint#PRICE_SCALE}; quantities are whole units of base currency.
 */
public final class PreTradeRiskGuard {

    public enum Result {
        ACCEPTED,
        REJECTED_FAT_FINGER_QUANTITY,
        REJECTED_FAT_FINGER_PRICE,
        REJECTED_NOP_LIMIT,
        REJECTED_CREDIT_LIMIT,
        REJECTED_UNKNOWN_CLIENT
    }

    /** Per-client risk limits. */
    public record ClientLimits(
            long maxTicketQuantity,
            long maxPriceDeviation,
            long nopLimit,
            long creditLimitUsd) {
    }

    private final Map<String, ClientLimits> limits = new HashMap<>();
    private final Map<String, Long> netOpenPositions = new HashMap<>();
    private final Map<String, Long> creditUsedUsd = new HashMap<>();

    public void configureClient(String clientId, ClientLimits clientLimits) {
        limits.put(clientId, clientLimits);
        netOpenPositions.putIfAbsent(clientId, 0L);
        creditUsedUsd.putIfAbsent(clientId, 0L);
    }

    /**
     * Checks a client order.
     *
     * @param price          order limit price (scaled)
     * @param referenceMid   current reference mid (scaled)
     * @param usdRate        USD value of one unit of the quote currency (scaled); {@link FixedPoint#PRICE_SCALE} for USD-quoted pairs
     */
    public Result check(String clientId, Side side, long quantity, long price, long referenceMid, long usdRate) {
        ClientLimits l = limits.get(clientId);
        if (l == null) {
            return Result.REJECTED_UNKNOWN_CLIENT;
        }
        if (quantity <= 0) {
            return Result.REJECTED_FAT_FINGER_QUANTITY;
        }
        if (quantity > l.maxTicketQuantity()) {
            return Result.REJECTED_FAT_FINGER_QUANTITY;
        }
        if (Math.abs(price - referenceMid) > l.maxPriceDeviation()) {
            return Result.REJECTED_FAT_FINGER_PRICE;
        }

        long currentNop = netOpenPositions.getOrDefault(clientId, 0L);
        long projectedNop = currentNop + side.sign() * quantity;
        if (Math.abs(projectedNop) > l.nopLimit()) {
            return Result.REJECTED_NOP_LIMIT;
        }

        long notionalUsd = usdNotional(quantity, price, usdRate);
        long projectedCredit = creditUsedUsd.getOrDefault(clientId, 0L) + notionalUsd;
        if (projectedCredit > l.creditLimitUsd()) {
            return Result.REJECTED_CREDIT_LIMIT;
        }
        return Result.ACCEPTED;
    }

    /** Records a fill against the client's NOP and credit usage. */
    public void onFill(String clientId, Side side, long quantity, long price, long usdRate) {
        netOpenPositions.merge(clientId, side.sign() * quantity, Long::sum);
        creditUsedUsd.merge(clientId, usdNotional(quantity, price, usdRate), Long::sum);
    }

    public long netOpenPosition(String clientId) {
        return netOpenPositions.getOrDefault(clientId, 0L);
    }

    public long creditUsedUsd(String clientId) {
        return creditUsedUsd.getOrDefault(clientId, 0L);
    }

    /** Resets credit usage, e.g. at the daily settlement cut. NOP is carried. */
    public void resetCreditUsage(String clientId) {
        creditUsedUsd.put(clientId, 0L);
    }

    static long usdNotional(long quantity, long price, long usdRate) {
        // quantity is unscaled, price and usdRate are scaled: each multiplyPrices divides by PRICE_SCALE once.
        long quoteNotional = FixedPoint.multiplyPrices(quantity, price);
        return FixedPoint.multiplyPrices(quoteNotional, usdRate);
    }
}
