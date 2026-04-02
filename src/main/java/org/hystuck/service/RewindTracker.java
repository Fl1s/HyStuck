package org.hystuck.service;

/**
 * Counts in-flight rewinds so {@link org.hystuck.systems.utils.RewindCompletionSystem} can spawn
 * the paradox clone only after {@link #allComplete()} (no pending rewind entities).
 */
public final class RewindTracker {

    private static int activeRewinds = 0;

    private RewindTracker() {
    }

    /**
     * Called when a rewind is queued through a {@link com.hypixel.hytale.component.CommandBuffer}.
     */
    public static void increment() {
        activeRewinds++;
    }

    /**
     * Called when a rewind finishes or is torn down.
     */
    public static void decrement() {
        activeRewinds = Math.max(0, activeRewinds - 1);
    }

    /**
     * Whether the active rewind counter is zero.
     *
     * @return {@code true} when no rewinds are currently counted as active
     */
    public static boolean allComplete() {
        return activeRewinds == 0;
    }

    /**
     * Clears the counter (e.g. world unload or tests).
     */
    public static void reset() {
        activeRewinds = 0;
    }
}