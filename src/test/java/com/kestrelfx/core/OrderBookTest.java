package com.kestrelfx.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class OrderBookTest {

    private static final long MS = 1_000_000L;

    @Test
    void aggregatesBestBidAndAskAcrossLiquidityProviders() {
        OrderBook book = new OrderBook("EUR/USD", 8);
        book.onQuote("LP-A", FixedPoint.parse("1.08420"), 5_000_000, FixedPoint.parse("1.08432"), 5_000_000, 0);
        book.onQuote("LP-B", FixedPoint.parse("1.08422"), 3_000_000, FixedPoint.parse("1.08430"), 3_000_000, 0);
        book.onQuote("LP-C", FixedPoint.parse("1.08422"), 2_000_000, FixedPoint.parse("1.08435"), 1_000_000, 0);

        assertEquals(FixedPoint.parse("1.08422"), book.bestBid(10 * MS));
        assertEquals(FixedPoint.parse("1.08430"), book.bestAsk(10 * MS));
        assertEquals("LP-B", book.bestBidLp(10 * MS));
        assertEquals("LP-B", book.bestAskLp(10 * MS));
        assertEquals(5_000_000, book.bestBidSize(10 * MS));
        assertEquals(3, book.liquidityProviderCount());
    }

    @Test
    void excludesStaleQuotesFromTopOfBook() {
        OrderBook book = new OrderBook("USD/SGD", 8, 500 * MS);
        book.onQuote("LP-SG1", FixedPoint.parse("1.34520"), 1_000_000, FixedPoint.parse("1.34530"), 1_000_000, 0);
        // LP-LD4 quoted a better bid, then stopped updating during LD4-SG1 cross-connect jitter.
        book.onQuote("LP-LD4", FixedPoint.parse("1.34525"), 1_000_000, FixedPoint.parse("1.34528"), 1_000_000, 0);
        book.onQuote("LP-SG1", FixedPoint.parse("1.34520"), 1_000_000, FixedPoint.parse("1.34530"), 1_000_000, 900 * MS);

        long now = 1_000 * MS;
        assertEquals(2, book.staleQuoteCount(now));
        assertEquals(FixedPoint.parse("1.34520"), book.bestBid(now));
        assertEquals(FixedPoint.parse("1.34530"), book.bestAsk(now));
        assertTrue(book.isStale("LP-LD4", Side.BUY, now));
        assertFalse(book.isStale("LP-SG1", Side.SELL, now));
    }

    @Test
    void tracksReceiveTimestampsPerLiquidityProvider() {
        OrderBook book = new OrderBook("EUR/USD", 4);
        book.onQuote("LP-A", FixedPoint.parse("1.08420"), 1_000_000, FixedPoint.parse("1.08430"), 1_000_000, 42 * MS);
        assertEquals(42 * MS, book.bidTimestamp("LP-A"));
        assertEquals(-1L, book.bidTimestamp("LP-UNKNOWN"));
    }

    @Test
    void clearedLiquidityProviderDropsOutOfBook() {
        OrderBook book = new OrderBook("EUR/USD", 4);
        book.onQuote("LP-A", FixedPoint.parse("1.08420"), 1_000_000, FixedPoint.parse("1.08430"), 1_000_000, 0);
        book.clearLp("LP-A");
        assertEquals(0, book.bestBid(0));
        assertEquals(0, book.bestAsk(0));
        assertNull(book.bestBidLp(0));
    }

    @Test
    void zeroSizeClearsOneSide() {
        OrderBook book = new OrderBook("EUR/USD", 4);
        book.onQuote("LP-A", FixedPoint.parse("1.08420"), 1_000_000, FixedPoint.parse("1.08430"), 1_000_000, 0);
        book.onQuote("LP-A", 0, 0, FixedPoint.parse("1.08431"), 1_000_000, MS);
        assertEquals(0, book.bestBid(MS));
        assertEquals(FixedPoint.parse("1.08431"), book.bestAsk(MS));
    }
}
