# Synthetic cross allocation benchmark

Branch: `perf/zero-alloc-synthetic-cross`
Ticket: KFX-118

## Setup

- Host: SG1 performance rack, isolated core, JDK 21 (ZGC disabled; G1GC with default pause target)
- Replay: LD4/NY4 overlap window, 2026-12-15, EUR/USD and USD/SGD top-of-book ticks (about 48k synthetic recomputations per second at peak)
- Measurement: GC pause times from `-Xlog:gc,gc+pause` plus per-event latency from the ring buffer timestamps

## Results

| Metric | `main` (BigDecimal + HashMap) | this branch (fixed-point long) |
|--------|-------------------------------|-------------------------------|
| Allocation per synthetic recompute | ~640 B | 0 B |
| p99 GC pause during LD4/NY4 overlap | 1.8 ms | < 80 µs |
| p99.9 synthetic recompute latency | 2.1 ms | 46 µs |
| Young GC frequency | ~3 / s | < 1 / min |

## Notes

1. The decimal `BigDecimal` overload is retained for configuration, reporting and tests. It allocates and must not be called from the matching thread.
2. Fixed-point multiplication rounds half-even at 8 decimal places; results are published at 6 decimals, matching the previous `BigDecimal` behaviour on the regression set.
