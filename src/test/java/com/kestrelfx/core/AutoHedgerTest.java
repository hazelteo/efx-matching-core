package com.kestrelfx.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class AutoHedgerTest {

    private static ExecutionReport fill(String execId, long lastQty, long cumQty, char status) {
        return new ExecutionReport("LP-CHILD-1", "SWEEP-1001", execId, "LP-TIER1-A", Side.BUY, lastQty, cumQty, status);
    }

    @Test
    void hedgesEachPartialFillOnceWhenReportsArriveInOrder() {
        AutoHedger hedger = new AutoHedger();

        AutoHedger.HedgeInstruction first = hedger.onExecutionReport(fill("EX-1", 3_000_000, 3_000_000, '1'));
        AutoHedger.HedgeInstruction second = hedger.onExecutionReport(fill("EX-2", 4_000_000, 7_000_000, '1'));
        AutoHedger.HedgeInstruction third = hedger.onExecutionReport(fill("EX-3", 3_000_000, 10_000_000, '2'));

        assertNotNull(first);
        assertEquals(3_000_000, first.quantity());
        assertEquals(4_000_000, second.quantity());
        assertEquals(3_000_000, third.quantity());
        assertEquals(10_000_000, hedger.hedgedQuantity("SWEEP-1001"));
    }

    @Test
    void ignoresReportWithNoNewFill() {
        AutoHedger hedger = new AutoHedger();
        hedger.onExecutionReport(fill("EX-1", 3_000_000, 3_000_000, '1'));
        // A status report (e.g. order restated) with zero lastQty and unchanged cumQty.
        assertNull(hedger.onExecutionReport(fill("EX-1-STATUS", 0, 3_000_000, '1')));
        assertEquals(3_000_000, hedger.hedgedQuantity("SWEEP-1001"));
    }

    @Test
    void hedgeSideFollowsChildOrderSide() {
        AutoHedger hedger = new AutoHedger();
        AutoHedger.HedgeInstruction hedge = hedger.onExecutionReport(fill("EX-1", 1_000_000, 1_000_000, '2'));
        assertEquals(Side.BUY, hedge.hedgeSide());
        assertEquals("LP-TIER1-A", hedge.lpId());
    }

    /**
     * Regression for KFX-131: after the LP session recovered, the final fill (CumQty 10M) was
     * delivered before the earlier partial (CumQty 3M). The late partial must not be hedged again.
     */
    @Test
    void doesNotDoubleHedgeOutOfOrderPartialFills() {
        AutoHedger hedger = new AutoHedger();

        AutoHedger.HedgeInstruction latest = hedger.onExecutionReport(fill("EX-3", 3_000_000, 10_000_000, '2'));
        AutoHedger.HedgeInstruction latePartial = hedger.onExecutionReport(fill("EX-1", 3_000_000, 3_000_000, '1'));
        AutoHedger.HedgeInstruction lateMiddle = hedger.onExecutionReport(fill("EX-2", 4_000_000, 7_000_000, '1'));

        assertEquals(10_000_000, latest.quantity());
        assertNull(latePartial);
        assertNull(lateMiddle);
        assertEquals(10_000_000, hedger.hedgedQuantity("SWEEP-1001"));
        assertEquals(2, hedger.outOfOrderReportsIgnored());
    }

    @Test
    void hedgesOnlyTheUncoveredPartOfAnOutOfOrderGap() {
        AutoHedger hedger = new AutoHedger();

        hedger.onExecutionReport(fill("EX-1", 3_000_000, 3_000_000, '1'));
        // EX-3 arrives before EX-2: hedge from 3M up to 10M.
        AutoHedger.HedgeInstruction gap = hedger.onExecutionReport(fill("EX-3", 3_000_000, 10_000_000, '2'));
        AutoHedger.HedgeInstruction lateMiddle = hedger.onExecutionReport(fill("EX-2", 4_000_000, 7_000_000, '1'));

        assertEquals(7_000_000, gap.quantity());
        assertNull(lateMiddle);
        assertEquals(10_000_000, hedger.hedgedQuantity("SWEEP-1001"));
    }

    @Test
    void ignoresReplayedDuplicateExecutionReport() {
        AutoHedger hedger = new AutoHedger();

        hedger.onExecutionReport(fill("EX-1", 3_000_000, 3_000_000, '1'));
        hedger.onExecutionReport(fill("EX-2", 4_000_000, 7_000_000, '1'));
        assertNull(hedger.onExecutionReport(fill("EX-2", 4_000_000, 7_000_000, '1')));

        assertEquals(7_000_000, hedger.hedgedQuantity("SWEEP-1001"));
        assertEquals(1, hedger.duplicateReportsIgnored());
    }

    @Test
    void tracksChildOrdersIndependentlyWithinOneSweep() {
        AutoHedger hedger = new AutoHedger();

        hedger.onExecutionReport(new ExecutionReport("LP-CHILD-1", "SWEEP-1001", "EX-1", "LP-TIER1-A", Side.BUY, 3_000_000, 3_000_000, '2'));
        hedger.onExecutionReport(new ExecutionReport("LP-CHILD-2", "SWEEP-1001", "EX-9", "LP-TIER1-B", Side.BUY, 2_000_000, 2_000_000, '2'));

        assertEquals(5_000_000, hedger.hedgedQuantity("SWEEP-1001"));
    }
}
