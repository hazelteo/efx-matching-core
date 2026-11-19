package com.kestrelfx.core;

/** Order or quote side, from the perspective of the party sending the message. */
public enum Side {
    BUY,
    SELL;

    public Side opposite() {
        return this == BUY ? SELL : BUY;
    }

    /** +1 for BUY, -1 for SELL; used for signed position (NOP) arithmetic. */
    public int sign() {
        return this == BUY ? 1 : -1;
    }
}
