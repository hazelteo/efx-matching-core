package com.kestrelfx.core;

/**
 * Normalised FIX 4.4 ExecutionReport (35=8) for a hedge or sweep child order sent to an LP.
 *
 * @param clOrdId     client order id of the LP child order
 * @param parentOrderId id of the client sweep order being hedged
 * @param execId      LP ExecID (17), unique per execution
 * @param lpId        liquidity provider that sent the report
 * @param side        side of the child order
 * @param lastQty     LastQty (32): quantity filled by this report
 * @param cumQty      CumQty (14): cumulative quantity filled on the child order
 * @param ordStatus   OrdStatus (39), e.g. '1' partially filled, '2' filled
 */
public record ExecutionReport(
        String clOrdId,
        String parentOrderId,
        String execId,
        String lpId,
        Side side,
        long lastQty,
        long cumQty,
        char ordStatus) {
}
