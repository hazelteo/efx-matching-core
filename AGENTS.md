# Engineering guidelines for AI coding agents

These rules apply to every automated or assisted change in `efx-matching-core`. Human reviewers enforce them on every pull request.

## 1. Zero heap allocations on the hot path

1.1. Code reachable from the matching thread's event handler must not allocate. That includes `new`, autoboxing, lambdas that capture, varargs, string concatenation, iterators over `HashMap`/`ArrayList`, and `BigDecimal` arithmetic.
1.2. Use pre-allocated arrays, primitive fields and mutable result holders owned by the caller.
1.3. Logging on the hot path must be deferred (write primitives to the ring buffer; format off-thread).
1.4. If a change adds an allocation on the hot path, it will be rejected even if tests pass.

## 2. Strict fixed-point pip math

2.1. Prices are `long` fixed-point with 8 decimal places (`FixedPoint.PRICE_SCALE = 100_000_000`). One pip is `0.0001` for most pairs and `0.01` for JPY pairs.
2.2. Never use `double` or `float` for prices, spreads, skews or notionals.
2.3. `BigDecimal` is permitted only in configuration loading, reporting and tests, never in quote or order processing.
2.4. Cross multiplication must round half-even and must guard against `long` overflow (use `Math.multiplyHigh` or equivalent).
2.5. Quantities are whole units of the base currency (`long`).

## 3. Mandatory latency regression tests

3.1. Any change to `OrderBook`, `SyntheticCrossCalculator`, `AutoHedger` or `PreTradeRiskGuard` must include or update a latency regression test or benchmark note.
3.2. Report p99 and p99.9 per-event latency from the LD4/NY4 overlap replay. A regression above 10% on p99 blocks merge.
3.3. Performance pull requests must state before/after GC pause numbers.

## 4. Execution reports and hedging

4.1. LP `ExecutionReport` messages may arrive duplicated or out of order after session recovery. Hedging logic must be idempotent per `ExecID` and must never hedge more than the order's cumulative filled quantity.
4.2. Add a regression test for every execution-report ordering bug that is fixed.

## 5. Calendars and NDFs

5.1. NDF fixing dates depend on regional holiday calendars (Seoul for USD/KRW, Taipei for USD/TWD) and the New York calendar. Calendar updates must be covered by tests for the affected tenors.
5.2. Fixing dates roll **preceding**; settlement dates roll **modified following**.

## 6. Workflow

6.1. Branch names: `perf/<topic>`, `fix/<topic>`, `feat/<topic>`.
6.2. Keep pull requests small and reviewable; explain the trading impact in the description.
6.3. Run `mvn -q verify` before pushing. Compiler warnings are errors.
