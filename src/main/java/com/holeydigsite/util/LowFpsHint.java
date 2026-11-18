package com.holeydigsite.util;

import java.util.function.IntSupplier;

/**
 * Decides when the one-off "try Potato" tip is due. Fed one frame time at a time by the client; the block entity count
 * is only asked for while the frame rate is low, so a healthy game does no extra work.
 */
public final class LowFpsHint {
    public static final long SLOW_FRAME_NANOS = 1_000_000_000L / 30;
    public static final long WINDOW_NANOS = 20_000_000_000L;
    public static final int MIN_BLOCK_ENTITIES = 36;
    /** A frame this long is a pause, a loading screen or a reload, not a slow game. */
    public static final long GAP_NANOS = 1_000_000_000L;
    private static final long RECOUNT_NANOS = 1_000_000_000L;

    private double average = 0;
    private long slowSince = -1;
    private long countedAt = Long.MIN_VALUE;
    private int count = 0;

    /** Returns true once the frame rate has been under 30 for 20 seconds with enough machines around. */
    public boolean frame(long nowNanos, long frameNanos, IntSupplier blockEntities) {
        if (frameNanos >= GAP_NANOS) {
            reset();
            return false;
        }
        average = average == 0 ? frameNanos : average * 0.9 + frameNanos * 0.1;
        if (average <= SLOW_FRAME_NANOS) {
            slowSince = -1;
            return false;
        }
        if (slowSince < 0) slowSince = nowNanos;
        if (nowNanos - slowSince < WINDOW_NANOS) return false;
        if (countedAt == Long.MIN_VALUE || nowNanos - countedAt >= RECOUNT_NANOS) {
            count = blockEntities.getAsInt();
            countedAt = nowNanos;
        }
        return count >= MIN_BLOCK_ENTITIES;
    }

    public void reset() {
        average = 0;
        slowSince = -1;
        countedAt = Long.MIN_VALUE;
    }
}
