package org.hystuck;

/**
 * Server simulation constants shared across rewind, recording, and spatial queries.
 */
public final class GameConstants {

    /**
     * Server tick rate (ticks per second). Used for time ↔ tick conversions in history and playback.
     */
    public static final int TICKS_PER_SECOND = 30;

    /**
     * Radius in blocks for {@code Nearby*} population (same as chunk-oriented naming elsewhere).
     */
    public static final float NEARBY_RADIUS_BLOCKS = 16.0F;

    /**
     * Squared radius for distance checks without {@code sqrt}.
     */
    public static final float NEARBY_RADIUS_SQ = NEARBY_RADIUS_BLOCKS * NEARBY_RADIUS_BLOCKS;

    /**
     * Radius in blocks for attributing block place/break events to a player for rewind history.
     */
    public static final float BLOCK_TRACK_RADIUS_BLOCKS = 32.0F;

    /**
     * Squared radius for block change tracking (place/break) relative to the player.
     */
    public static final float BLOCK_TRACK_RADIUS_SQ = BLOCK_TRACK_RADIUS_BLOCKS * BLOCK_TRACK_RADIUS_BLOCKS;

    private GameConstants() {
    }

    /**
     * Converts a wall-clock duration in seconds to an integer tick count using {@link #TICKS_PER_SECOND}.
     *
     * @param seconds duration in seconds (may be fractional; result is truncated toward zero)
     * @return equivalent number of server ticks
     */
    public static long secondsToTicks(float seconds) {
        return (long) (seconds * (float) TICKS_PER_SECOND);
    }

    /**
     * Converts a tick delta to seconds using {@link #TICKS_PER_SECOND}.
     *
     * @param tickDelta number of ticks elapsed
     * @return duration in seconds
     */
    public static float tickDeltaToSeconds(long tickDelta) {
        return tickDelta / (float) TICKS_PER_SECOND;
    }
}
