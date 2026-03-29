package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.GameConstants;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Ring buffer of recent poses/stats for rewind. New samples are pushed to the front; oldest drop when
 * {@code size > maxSamples}.
 *
 * <p>Capacity: {@code maxSamples ≈ maxHistorySeconds * (TICKS_PER_SECOND / sampleIntervalTicks)}
 * ({@link org.hystuck.GameConstants#TICKS_PER_SECOND}). Available span in seconds is
 * {@code (newestTick - oldestTick) / TICKS_PER_SECOND}. Rewind path walks from newest toward older ticks until
 * {@code targetTick = currentTick - secondsToTicks(seconds)}.</p>
 */
public class PositionHistoryComponent implements Component<EntityStore> {
    private final Deque<TimestampedPosition> history;
    private final int sampleIntervalTicks;
    private final int maxHistorySeconds;
    private final int maxSamples;
    private long lastSampleTick;

    /**
     * Configures sampling cadence and maximum retained span.
     *
     * @param sampleIntervalTicks minimum ticks between stored samples (must divide {@link GameConstants#TICKS_PER_SECOND} evenly for clean rates)
     * @param maxHistorySeconds     cap on how many seconds of history the ring buffer represents
     */
    public PositionHistoryComponent(int sampleIntervalTicks, int maxHistorySeconds) {
        this.history = new ArrayDeque<>();
        this.lastSampleTick = -1L;
        this.sampleIntervalTicks = sampleIntervalTicks;
        this.maxHistorySeconds = maxHistorySeconds;
        int samplesPerSecond = GameConstants.TICKS_PER_SECOND / sampleIntervalTicks;
        this.maxSamples = maxHistorySeconds * samplesPerSecond;
    }

    /**
     * Plugin-registered {@link ComponentType} for this component.
     *
     * @return registered component type from {@link HyStuck}
     */
    @Nonnull
    public static ComponentType<EntityStore, PositionHistoryComponent> getComponentType() {
        return HyStuck.get().getPositionHistoryComponentType();
    }

    /**
     * Records a new sample when the sample interval has elapsed, evicting oldest entries past {@code maxSamples}.
     *
     * @param currentTick world tick
     * @param position    pose position
     * @param rotation    body rotation
     * @param velocity    velocity vector
     * @param movement    movement flags snapshot
     * @param stats       health/stamina snapshot
     * @return {@code true} if a sample was stored this call
     */
    public boolean maybeSample(long currentTick,
                               @Nonnull Vector3d position,
                               @Nonnull Vector3f rotation,
                               @Nonnull Vector3d velocity,
                               @Nonnull MovementSnapshot movement,
                               @Nonnull StatsSnapshot stats) {
        if (this.lastSampleTick >= 0L && currentTick - this.lastSampleTick < sampleIntervalTicks) {
            return false;
        }
        this.history.addFirst(new TimestampedPosition(
                position.clone(), rotation.clone(), velocity.clone(),
                movement, stats, currentTick));
        this.lastSampleTick = currentTick;
        while (this.history.size() > maxSamples) this.history.removeLast();
        return true;
    }

    /**
     * Builds a path from newest stored sample toward older ticks until the tick for {@code seconds} ago is reached.
     *
     * @param seconds     rewind duration in seconds
     * @param currentTick current world tick
     * @return copied path, newest-first, or {@code null} if empty
     */
    @Nullable
    public List<TimestampedPosition> getRewindHistory(float seconds, long currentTick) {
        if (this.history.isEmpty()) return null;
        long targetTick = currentTick - GameConstants.secondsToTicks(seconds);
        List<TimestampedPosition> path = new ArrayList<>();
        for (TimestampedPosition p : this.history) {
            path.add(p.copy());
            if (p.tickNumber() <= targetTick) break;
        }
        return path.isEmpty() ? null : path;
    }

    /**
     * Removes all samples and resets the sample tick cursor.
     */
    public void clearHistory() {
        this.history.clear();
        this.lastSampleTick = -1L;
    }

    /**
     * Current ring buffer occupancy.
     *
     * @return number of samples currently stored
     */
    public int getHistorySize() {
        return this.history.size();
    }

    /**
     * Configured cap from construction.
     *
     * @return configured upper bound on representable history span
     */
    public int getMaxHistorySeconds() {
        return this.maxHistorySeconds;
    }

    /**
     * Whether stored samples cover a rewind of the given length.
     *
     * @param seconds requested rewind duration
     * @return {@code true} if {@link #getAvailableSeconds()} covers {@code seconds}
     */
    public boolean hasEnoughHistory(float seconds) {
        return this.getAvailableSeconds() >= seconds;
    }

    /**
     * Wall-clock span covered by the oldest and newest samples.
     *
     * @return span from oldest to newest sample in seconds, or {@code 0} if fewer than two samples
     */
    public float getAvailableSeconds() {
        if (this.history.size() < 2) return 0.0F;
        return GameConstants.tickDeltaToSeconds(
                this.history.getFirst().tickNumber() - this.history.getLast().tickNumber());
    }

    /**
     * Clones buffer settings and copies deque entries into a new component.
     *
     * @return deep copy of the deque contents (shared {@link TimestampedPosition} references are re-wrapped in a new component)
     */
    @Nonnull
    @Override
    public Component<EntityStore> clone() {
        PositionHistoryComponent cloned = new PositionHistoryComponent(this.sampleIntervalTicks, this.maxHistorySeconds);
        for (TimestampedPosition p : this.history) cloned.history.addLast(p);
        cloned.lastSampleTick = this.lastSampleTick;
        return cloned;
    }

    @Override
    public String toString() {
        return "PositionHistoryComponent{size=" + history.size() + ", maxSamples=" + maxSamples + "}";
    }

    /**
     * Compact movement flags stored with each history sample.
     *
     * @param onGround   whether feet are on ground
     * @param inFluid    whether in fluid
     * @param isSprinting sprinting
     * @param isCrouching crouching
     * @param isIdle     idle
     * @param isFalling  falling
     * @param isJumping  jumping
     */
    public record MovementSnapshot(
            boolean onGround,
            boolean inFluid,
            boolean isSprinting,
            boolean isCrouching,
            boolean isIdle,
            boolean isFalling,
            boolean isJumping
    ) {
        public static final MovementSnapshot DEFAULT = new MovementSnapshot(
                true, false, false, false, true,
                false, false
        );
    }

    /**
     * Health and stamina snapshot for a history sample.
     *
     * @param health     current health
     * @param maxHealth  max health
     * @param stamina    current stamina
     * @param maxStamina max stamina
     */
    public record StatsSnapshot(
            float health,
            float maxHealth,
            float stamina,
            float maxStamina
    ) {
        public static final StatsSnapshot DEFAULT = new StatsSnapshot(20.0F, 20.0F, 100.0F, 100.0F);
    }

    /**
     * Single pose/stats sample at a world tick.
     *
     * @param position   world position
     * @param rotation   body rotation
     * @param velocity   velocity
     * @param movement   movement flags
     * @param stats      health/stamina
     * @param tickNumber server tick when sampled
     */
    public record TimestampedPosition(
            Vector3d position,
            Vector3f rotation,
            Vector3d velocity,
            MovementSnapshot movement,
            StatsSnapshot stats,
            long tickNumber
    ) {
        /**
         * Copies position/velocity vectors for safe mutation outside the deque.
         *
         * @return deep copy of vectors; movement/stats and tick unchanged
         */
        public TimestampedPosition copy() {
            return new TimestampedPosition(
                    position.clone(), rotation.clone(), velocity.clone(),
                    movement, stats, tickNumber);
        }
    }
}