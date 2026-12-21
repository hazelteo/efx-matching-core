package com.kestrelfx.core;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Hedges client sweep fills by tracking fills on the LP child orders that make up the sweep.
 *
 * <p>When a client sweep executes against several LPs, each LP child order reports its fills with
 * ExecutionReport messages. The hedger converts newly filled quantity into hedge instructions for
 * the warehouse / auto-hedge strategy.
 *
 * <p>LP ExecutionReports can be replayed after a session recovery, duplicated or delivered out of
 * order. For each LP child order the hedger tracks:
 * <ul>
 *   <li>the set of {@code ExecID}s already processed, so a replayed report is ignored; and</li>
 *   <li>the highest cumulative quantity ({@code CumQty}) already hedged, so a late report whose
 *       cumulative quantity is already covered by a newer report is ignored.</li>
 * </ul>
 * The hedged quantity for a parent sweep can therefore never exceed the cumulative filled quantity
 * reported by its LP child orders.
 */
public final class AutoHedger {

    /** Hedge instruction emitted for newly filled quantity. */
    public record HedgeInstruction(String parentOrderId, String lpId, Side hedgeSide, long quantity) {
    }

    private static final class ChildOrderState {
        long highestCumQty;
        final Set<String> seenExecIds = new HashSet<>();
    }

    private final Map<String, ChildOrderState> childOrders = new HashMap<>();
    private final Map<String, Long> hedgedByParent = new HashMap<>();
    private long duplicateReportsIgnored;
    private long outOfOrderReportsIgnored;

    /**
     * Processes an LP execution report and returns the hedge instruction for the newly filled
     * quantity, or {@code null} if nothing new was filled.
     */
    public HedgeInstruction onExecutionReport(ExecutionReport report) {
        if (report.lastQty() < 0 || report.cumQty() < 0) {
            throw new IllegalArgumentException("fill quantities must be non-negative");
        }
        ChildOrderState state = childOrders.computeIfAbsent(report.clOrdId(), k -> new ChildOrderState());

        if (!state.seenExecIds.add(report.execId())) {
            duplicateReportsIgnored++;
            return null;
        }

        if (report.cumQty() <= state.highestCumQty) {
            // Late or out-of-order report: its fill is already included in a higher CumQty we hedged.
            if (report.lastQty() > 0) {
                outOfOrderReportsIgnored++;
            }
            return null;
        }

        long newlyFilled = report.cumQty() - state.highestCumQty;
        state.highestCumQty = report.cumQty();

        hedgedByParent.merge(report.parentOrderId(), newlyFilled, Long::sum);
        return new HedgeInstruction(report.parentOrderId(), report.lpId(), report.side(), newlyFilled);
    }

    /** Total quantity hedged so far for a client sweep order. */
    public long hedgedQuantity(String parentOrderId) {
        return hedgedByParent.getOrDefault(parentOrderId, 0L);
    }

    /** Number of replayed reports ignored because their ExecID was already processed. */
    public long duplicateReportsIgnored() {
        return duplicateReportsIgnored;
    }

    /** Number of late reports ignored because their cumulative quantity was already hedged. */
    public long outOfOrderReportsIgnored() {
        return outOfOrderReportsIgnored;
    }
}
