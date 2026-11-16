# efx-matching-core

Core matching, synthetic pricing, auto-hedging and pre-trade risk engine for **Kestrel FX**, a Singapore-headquartered institutional e-FX technology vendor.

Kestrel FX provides banks, brokers and regional liquidity providers with a liquidity aggregator and smart order router, sell-side price construction, and a microsecond tick-to-trade matching core. This repository contains the Java engine that runs inside the matching process.

## Architecture overview

```
  LP / ECN FIX 4.4 sessions          Client FIX 4.4 / API sessions
            |                                     |
            v                                     v
   +------------------+                  +------------------+
   | FIX 4.4 gateway  |  -- quotes -->   | FIX 4.4 gateway  |  -- orders -->
   +------------------+                  +------------------+
            \                                     /
             v                                   v
        +-------------------------------------------------+
        |        LMAX-style ring buffer event pipeline     |
        |  (single matching thread, pinned core, no locks)  |
        +-------------------------------------------------+
             |             |              |            |
             v             v              v            v
        OrderBook   SyntheticCross   PreTradeRisk   AutoHedger
                    Calculator         Guard
             |                                         |
             v                                         v
        tick recorder (efx-tick-store)          hedge orders to LPs
```

### Colo footprint

| Site | Facility | Role |
|------|----------|------|
| **SG1** | Singapore | Primary matching site for APAC clients and Asian NDFs (USD/KRW, USD/TWD, USD/INR) |
| **LD4** | London | European LP connectivity and London session pricing |
| **NY4** | New York | North American LP connectivity; LD4/NY4 overlap is the peak load window |

All sites run on-premise RHEL on Nutanix clusters. Client data stays in-region.

### Design principles

1. **Zero-GC hot path.** The matching thread must not allocate on the heap while processing a quote or order. Prices and quantities are carried as primitive `long` values in fixed-point (price scale `1e-8`).
2. **LMAX-style ring buffer event pipeline.** Gateway IO threads publish normalised events (quotes, orders, execution reports) onto a pre-allocated ring buffer. A single matching thread consumes events in sequence, which keeps the order book single-writer and lock-free.
3. **FIX 4.4 gateway interface.** LP and client sessions speak FIX 4.4 (with FIX 4.2 and 5.0 dialects at the gateway edge). The gateway translates wire messages into fixed-layout events before they enter the ring buffer.
4. **Pre-trade risk guard.** Every client order passes Net Open Position (NOP), fat-finger ticket limit and counterparty credit checks before it reaches the book. Rejects are returned without touching the matching logic.
5. **Aggregated multi-LP book.** `OrderBook` merges quotes from all connected LPs per symbol and tracks the receive timestamp of each LP quote so stale prices can be excluded from the aggregated top of book.

## Modules in this repository

| Class | Responsibility |
|-------|----------------|
| `OrderBook` | Multi-LP aggregated book with per-LP stale-quote timestamp tracking |
| `SyntheticCrossCalculator` | Synthetic crosses, e.g. EUR/USD x USD/SGD -> EUR/SGD |
| `AutoHedger` | Hedges client sweep fills against LPs |
| `PreTradeRiskGuard` | NOP limits, fat-finger ticket limits, counterparty credit |
| `NdfFixingCalendar` | NDF fixing and settlement date rolls for USD/KRW and USD/TWD |

## Building

Requires JDK 21 and Maven 3.9+.

```bash
mvn -q verify
```

## Latency regression

Latency regression runs are executed nightly on the SG1 performance rack during the LD4/NY4 overlap replay. See [AGENTS.md](AGENTS.md) for the rules contributors and coding agents must follow.
