package com.kestrelfx.core;

/**
 * Multi-LP aggregated order book for a single symbol.
 *
 * <p>Each liquidity provider streams one bid and one offer per symbol. The book stores the latest
 * quote per LP in pre-allocated arrays and records the receive timestamp (nanoseconds, monotonic)
 * so that quotes older than the stale threshold can be excluded from the aggregated top of book.
 *
 * <p>The book is single-writer: only the matching thread mutates it.
 */
public final class OrderBook {

    /** Default staleness threshold: 500 ms. */
    public static final long DEFAULT_STALE_AFTER_NANOS = 500_000_000L;

    private final String symbol;
    private final long staleAfterNanos;

    private final String[] lpIds;
    private final long[] bidPrices;
    private final long[] bidSizes;
    private final long[] bidTimestamps;
    private final long[] askPrices;
    private final long[] askSizes;
    private final long[] askTimestamps;
    private final boolean[] bidPresent;
    private final boolean[] askPresent;
    private int lpCount;

    public OrderBook(String symbol, int maxLiquidityProviders) {
        this(symbol, maxLiquidityProviders, DEFAULT_STALE_AFTER_NANOS);
    }

    public OrderBook(String symbol, int maxLiquidityProviders, long staleAfterNanos) {
        if (maxLiquidityProviders <= 0) {
            throw new IllegalArgumentException("maxLiquidityProviders must be positive");
        }
        this.symbol = symbol;
        this.staleAfterNanos = staleAfterNanos;
        this.lpIds = new String[maxLiquidityProviders];
        this.bidPrices = new long[maxLiquidityProviders];
        this.bidSizes = new long[maxLiquidityProviders];
        this.bidTimestamps = new long[maxLiquidityProviders];
        this.askPrices = new long[maxLiquidityProviders];
        this.askSizes = new long[maxLiquidityProviders];
        this.askTimestamps = new long[maxLiquidityProviders];
        this.bidPresent = new boolean[maxLiquidityProviders];
        this.askPresent = new boolean[maxLiquidityProviders];
    }

    public String symbol() {
        return symbol;
    }

    public int liquidityProviderCount() {
        return lpCount;
    }

    /**
     * Applies a two-sided LP quote. A size of zero clears that side for the LP.
     *
     * @param receivedNanos monotonic receive timestamp of the quote
     */
    public void onQuote(String lpId, long bidPrice, long bidSize, long askPrice, long askSize, long receivedNanos) {
        int idx = indexOfLp(lpId);
        if (idx < 0) {
            idx = registerLp(lpId);
        }
        if (bidSize > 0) {
            bidPrices[idx] = bidPrice;
            bidSizes[idx] = bidSize;
            bidTimestamps[idx] = receivedNanos;
            bidPresent[idx] = true;
        } else {
            bidPresent[idx] = false;
        }
        if (askSize > 0) {
            askPrices[idx] = askPrice;
            askSizes[idx] = askSize;
            askTimestamps[idx] = receivedNanos;
            askPresent[idx] = true;
        } else {
            askPresent[idx] = false;
        }
    }

    /** Removes both sides of an LP's quote, e.g. when its FIX session disconnects. */
    public void clearLp(String lpId) {
        int idx = indexOfLp(lpId);
        if (idx >= 0) {
            bidPresent[idx] = false;
            askPresent[idx] = false;
        }
    }

    /** Best non-stale bid price across all LPs, or {@code 0} if none. */
    public long bestBid(long nowNanos) {
        long best = 0;
        for (int i = 0; i < lpCount; i++) {
            if (bidPresent[i] && !isStale(bidTimestamps[i], nowNanos) && bidPrices[i] > best) {
                best = bidPrices[i];
            }
        }
        return best;
    }

    /** Best non-stale offer price across all LPs, or {@code 0} if none. */
    public long bestAsk(long nowNanos) {
        long best = 0;
        for (int i = 0; i < lpCount; i++) {
            if (askPresent[i] && !isStale(askTimestamps[i], nowNanos) && (best == 0 || askPrices[i] < best)) {
                best = askPrices[i];
            }
        }
        return best;
    }

    /** LP quoting the best non-stale bid, or {@code null}. */
    public String bestBidLp(long nowNanos) {
        int bestIdx = -1;
        for (int i = 0; i < lpCount; i++) {
            if (bidPresent[i] && !isStale(bidTimestamps[i], nowNanos)
                    && (bestIdx < 0 || bidPrices[i] > bidPrices[bestIdx])) {
                bestIdx = i;
            }
        }
        return bestIdx < 0 ? null : lpIds[bestIdx];
    }

    /** LP quoting the best non-stale offer, or {@code null}. */
    public String bestAskLp(long nowNanos) {
        int bestIdx = -1;
        for (int i = 0; i < lpCount; i++) {
            if (askPresent[i] && !isStale(askTimestamps[i], nowNanos)
                    && (bestIdx < 0 || askPrices[i] < askPrices[bestIdx])) {
                bestIdx = i;
            }
        }
        return bestIdx < 0 ? null : lpIds[bestIdx];
    }

    /** Aggregated non-stale bid size at the best bid price. */
    public long bestBidSize(long nowNanos) {
        long best = bestBid(nowNanos);
        long size = 0;
        if (best == 0) {
            return 0;
        }
        for (int i = 0; i < lpCount; i++) {
            if (bidPresent[i] && !isStale(bidTimestamps[i], nowNanos) && bidPrices[i] == best) {
                size += bidSizes[i];
            }
        }
        return size;
    }

    /** Number of LP quotes (either side) that are present but older than the stale threshold. */
    public int staleQuoteCount(long nowNanos) {
        int count = 0;
        for (int i = 0; i < lpCount; i++) {
            if (bidPresent[i] && isStale(bidTimestamps[i], nowNanos)) {
                count++;
            }
            if (askPresent[i] && isStale(askTimestamps[i], nowNanos)) {
                count++;
            }
        }
        return count;
    }

    /** Receive timestamp of an LP's bid, or {@code -1} if the LP has no bid. */
    public long bidTimestamp(String lpId) {
        int idx = indexOfLp(lpId);
        return idx >= 0 && bidPresent[idx] ? bidTimestamps[idx] : -1L;
    }

    public boolean isStale(String lpId, Side side, long nowNanos) {
        int idx = indexOfLp(lpId);
        if (idx < 0) {
            return true;
        }
        if (side == Side.BUY) {
            return !bidPresent[idx] || isStale(bidTimestamps[idx], nowNanos);
        }
        return !askPresent[idx] || isStale(askTimestamps[idx], nowNanos);
    }

    private boolean isStale(long timestampNanos, long nowNanos) {
        return nowNanos - timestampNanos > staleAfterNanos;
    }

    private int indexOfLp(String lpId) {
        for (int i = 0; i < lpCount; i++) {
            if (lpIds[i].equals(lpId)) {
                return i;
            }
        }
        return -1;
    }

    private int registerLp(String lpId) {
        if (lpCount == lpIds.length) {
            throw new IllegalStateException("order book " + symbol + " exceeded max liquidity providers");
        }
        lpIds[lpCount] = lpId;
        return lpCount++;
    }
}
