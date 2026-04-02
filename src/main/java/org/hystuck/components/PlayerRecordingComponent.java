package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.GameConstants;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Per-player recording buffer used to spawn paradox clones: frames are evicted from the front when full.
 *
 * <p>Max frames: {@code maxHistorySeconds * (TICKS_PER_SECOND / sampleIntervalTicks)}.
 * {@link #extractPlaybackFrames(float, long)} keeps frames with {@code tick >= currentTick - secondsToTicks(seconds)}.
 * {@link #getMaxAllowedRewindSeconds(long)} caps rewind by both buffer span and session length since {@code joinTick}.</p>
 */
public class PlayerRecordingComponent implements Component<EntityStore> {

    private final Deque<Frame> frames;
    private final int sampleIntervalTicks;
    private final int maxHistorySeconds;
    private final int maxFrames;
    private final long joinTick;
    private long lastSampleTick = -1L;
    private long lastExtractionEndTick = Long.MIN_VALUE;

    /**
     * Configures sampling cadence, buffer size, and session start tick.
     *
     * @param sampleIntervalTicks ticks between stored frames
     * @param maxHistorySeconds   cap on buffer span (drives {@code maxFrames})
     * @param joinTick            world tick when the player session started (session length cap)
     */
    public PlayerRecordingComponent(int sampleIntervalTicks, int maxHistorySeconds, long joinTick) {
        this.sampleIntervalTicks = sampleIntervalTicks;
        this.maxHistorySeconds = maxHistorySeconds;
        this.maxFrames = maxHistorySeconds * (GameConstants.TICKS_PER_SECOND / sampleIntervalTicks);
        this.frames = new ArrayDeque<>(this.maxFrames);
        this.joinTick = joinTick;
    }

    /**
     * Plugin-registered {@link ComponentType} for this component.
     *
     * @return registered component type from {@link HyStuck}
     */
    @Nonnull
    public static ComponentType<EntityStore, PlayerRecordingComponent> getComponentType() {
        return HyStuck.get().getPlayerRecordingComponentType();
    }

    /**
     * Appends a frame when the sample interval elapsed; drops oldest frames when over capacity.
     *
     * @param currentTick  world tick
     * @param position     feet/world position
     * @param rotation     body rotation
     * @param headRotation head rotation
     * @param onGround     on ground
     * @param inFluid      in fluid
     * @param sprinting    sprinting
     * @param crouching    crouching
     * @param idle         idle
     * @param falling      falling
     * @param health       current health
     * @param maxHealth    max health
     * @param stamina      stamina
     * @param maxStamina   max stamina
     * @param jumping      jumping
     * @param inventory    inventory snapshot for this sample
     * @return {@code true} if a frame was recorded this call
     */
    public boolean maybeSample(long currentTick,
                               @Nonnull Vector3d position,
                               @Nonnull Vector3f rotation,
                               @Nonnull Vector3f headRotation,
                               boolean onGround,
                               boolean walking,
                               boolean running,
                               boolean inFluid,
                               boolean sprinting,
                               boolean crouching,
                               boolean idle,
                               boolean falling,
                               float health,
                               float maxHealth,
                               float stamina,
                               float maxStamina,
                               boolean jumping,
                               boolean climbing,
                               @Nonnull InventorySnapshot inventory
    ) {
        if (lastSampleTick >= 0 && currentTick - lastSampleTick < sampleIntervalTicks) {
            return false;
        }
        if (frames.size() >= maxFrames) {
            frames.removeFirst();
        }
        frames.addLast(new Frame(
                position.clone(),
                rotation.clone(),
                headRotation.clone(),
                onGround,
                walking,
                running,
                inFluid,
                sprinting,
                crouching,
                idle,
                falling,
                jumping,
                climbing,
                health,
                maxHealth,
                stamina,
                maxStamina,
                currentTick,
                inventory
        ));
        lastSampleTick = currentTick;
        return true;
    }

    /**
     * Copies frames whose tick is at or after {@code currentTick - secondsToTicks(seconds)} (inclusive cutoff).
     *
     * @param seconds     window length in seconds
     * @param currentTick current world tick
     * @return ordered frames for clone playback (may be empty)
     */
    @Nonnull
    public List<Frame> extractPlaybackFrames(float seconds, long currentTick) {
        long cutoffTick = currentTick - GameConstants.secondsToTicks(seconds);
        List<Frame> result = new ArrayList<>();
        for (Frame f : frames) {
            if (f.tickNumber() >= cutoffTick) {
                result.add(f);
            }
        }
        if (!result.isEmpty()) {
            lastExtractionEndTick = currentTick;
        }
        return result;
    }

    /**
     * Wall-clock span covered by the oldest and newest frames.
     *
     * @return span from oldest to newest frame in seconds, or {@code 0} if fewer than two frames
     */
    public float getAvailableSeconds() {
        if (frames.size() < 2) return 0.0F;
        return GameConstants.tickDeltaToSeconds(frames.getLast().tickNumber() - frames.getFirst().tickNumber());
    }

    /**
     * Limits rewind/clone duration to both recorded span and time since {@link #joinTick}.
     *
     * @param currentTick current world tick
     * @return minimum of session length and {@link #getAvailableSeconds()}
     */
    public float getMaxAllowedRewindSeconds(long currentTick) {
        float sessionSeconds = GameConstants.tickDeltaToSeconds(currentTick - joinTick);
        return Math.min(sessionSeconds, getAvailableSeconds());
    }

    /**
     * Whether the buffer spans at least {@code seconds} of recorded time.
     *
     * @param seconds requested duration
     * @return {@code true} if {@link #getAvailableSeconds()} covers {@code seconds}
     */
    public boolean hasEnoughHistory(float seconds) {
        return getAvailableSeconds() >= seconds;
    }

    /**
     * @return copy containing the same frame deque
     */
    @Override
    public Component<EntityStore> clone() {
        PlayerRecordingComponent c = new PlayerRecordingComponent(sampleIntervalTicks, maxHistorySeconds, joinTick);
        c.frames.addAll(this.frames);
        c.lastSampleTick = this.lastSampleTick;
        c.lastExtractionEndTick = this.lastExtractionEndTick;
        return c;
    }

    /**
     * One recorded player sample for clone playback.
     *
     * @param position     world position
     * @param rotation     body rotation
     * @param headRotation head rotation
     * @param onGround     on ground
     * @param inFluid      in fluid
     * @param isSprinting  sprinting
     * @param isCrouching  crouching
     * @param isIdle       idle
     * @param isFalling    falling
     * @param isJumping    jumping
     * @param health       current health
     * @param maxHealth    max health
     * @param stamina      stamina
     * @param maxStamina   max stamina
     * @param tickNumber   server tick when sampled
     * @param inventory    copied inventory snapshot for clone playback
     */
    public record Frame(
            Vector3d position,
            Vector3f rotation,
            Vector3f headRotation,
            boolean onGround,
            boolean isWalking,
            boolean isRunning,
            boolean inFluid,
            boolean isSprinting,
            boolean isCrouching,
            boolean isIdle,
            boolean isFalling,
            boolean isJumping,
            boolean isClimbing,
            float health,
            float maxHealth,
            float stamina,
            float maxStamina,
            long tickNumber,
            @Nonnull InventorySnapshot inventory
    ) {
    }
}
