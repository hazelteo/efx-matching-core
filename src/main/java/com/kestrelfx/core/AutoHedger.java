package com.kestrelfx.core;

import java.util.HashMap;
import java.util.Map;

/**
 * Hedges client sweep fills by tracking fills on the LP child orders that make up the sweep.
 *
 * <p>When a client sweep executes against several LPs, each LP child order reports its fills with
 * ExecutionReport messages. The hedger converts newly filled quantity into hedge instructions for
 * the warehouse / auto-hedge strategy.
 *
 * <p>Known issue (KFX-131): after a session recovery an LP may replay ExecutionReports out of
 * order. This implementation derives the newly filled quantity from {@code lastQty} whenever the
 * report's {@code cumQty} does not advance beyond the highest cumulative quantity seen, which
 * double-counts a partial fill that was already included in a later cumulative quantity.
 */
public final class AutoHedger {

    /** Hedge instruction emitted for newly filled quantity. */
    public record HedgeInstruction(String parentOrderId, String lpId, Side hedgeSide, long quantity) {
    }

    private static final class ChildOrderState {
        long highestCumQty;
    }

    private final Map<String, ChildOrderState> childOrders = new HashMap<>();
    private final Map<String, Long> hedgedByParent = new HashMap<>();

    /**
     * Processes an LP execution report and returns the hedge instruction for the newly filled
     * quantity, or {@code null} if nothing new was filled.
     */
    public HedgeInstruction onExecutionReport(ExecutionReport report) {
        if (report.lastQty() < 0 || report.cumQty() < 0) {
            throw new IllegalArgumentException("fill quantities must be non-negative");
        }
        ChildOrderState state = childOrders.computeIfAbsent(report.clOrdId(), k -> new ChildOrderState());

        long newlyFilled;
        if (report.cumQty() > state.highestCumQty) {
            newlyFilled = report.cumQty() - state.highestCumQty;
            state.highestCumQty = report.cumQty();
        } else {
            // Report did not advance CumQty: assume it is a late partial that we have not hedged.
            newlyFilled = report.lastQty();
        }

        if (newlyFilled <= 0) {
            return null;
        }
        hedgedByParent.merge(report.parentOrderId(), newlyFilled, Long::sum);
        return new HedgeInstruction(report.parentOrderId(), report.lpId(), report.side(), newlyFilled);
    }

    /** Total quantity hedged so far for a client sweep order. */
    public long hedgedQuantity(String parentOrderId) {
        return hedgedByParent.getOrDefault(parentOrderId, 0L);
    }
}
