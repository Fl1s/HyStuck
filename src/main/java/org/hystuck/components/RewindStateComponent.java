package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

/**
 * Active rewind playback state: interpolates along a path of {@link PositionHistoryComponent.TimestampedPosition}
 * samples over wall-clock time.
 *
 * <p>Real playback duration is {@code rewindSeconds * speedMultiplier} where
 * {@code speedMultiplier = 1 / playbackSpeed} (from {@link org.hystuck.service.RewindService#triggerRewind}).
 * Position/health/stamina interpolate between segments; rotation components use shortest-angle interpolation.</p>
 */
public class RewindStateComponent implements Component<EntityStore> {
    private final List<PositionHistoryComponent.TimestampedPosition> rewindPath;
    private final long startTick;
    private final float totalDurationSeconds;
    private final float speedMultiplier;
    private final boolean originalCanFly;
    private final boolean originalFlying;
    private int currentPathIndex = 0;
    private float elapsedTime = 0.0F;
    private final Ref<EntityStore> trackerOwner;

    /**
     * Captures rewind path, timing, and movement settings to restore after playback.
     *
     * @param rewindPath        newest-first path from {@link PositionHistoryComponent#getRewindHistory}
     * @param startTick         world tick when rewind began
     * @param rewindSeconds     requested rewind span in seconds (before speed scaling)
     * @param speedMultiplier   {@code 1 / playbackSpeed}; stretches real playback duration
     * @param originalCanFly    movement setting to restore after rewind
     * @param originalFlying    flying state to restore after rewind
     */
    public RewindStateComponent(@Nonnull List<PositionHistoryComponent.TimestampedPosition> rewindPath,
                                long startTick,
                                float rewindSeconds,
                                float speedMultiplier,
                                boolean originalCanFly,
                                boolean originalFlying, Ref<EntityStore> trackerOwner) {
        this.rewindPath = rewindPath;
        this.startTick = startTick;
        this.trackerOwner = trackerOwner;
        this.totalDurationSeconds = rewindSeconds * speedMultiplier;
        this.speedMultiplier = speedMultiplier;
        this.originalCanFly = originalCanFly;
        this.originalFlying = originalFlying;
    }

    /**
     * Plugin-registered {@link ComponentType} for this component.
     *
     * @return registered component type from {@link HyStuck}
     */
    @Nonnull
    public static ComponentType<EntityStore, RewindStateComponent> getComponentType() {
        return HyStuck.get().getRewindStateComponentType();
    }

    private static Vector3f lerpRotation(Vector3f a, Vector3f b, float t) {
        return new Vector3f(lerpAngle(a.getX(), b.getX(), t), lerpAngle(a.getY(), b.getY(), t), lerpAngle(a.getZ(), b.getZ(), t));
    }

    private static float lerpAngle(float a, float b, float t) {
        float diff;
        for (diff = b - a; diff > (float) Math.PI; diff -= ((float) Math.PI * 2F)) {
        }

        while (diff < -(float) Math.PI) {
            diff += ((float) Math.PI * 2F);
        }

        return a + diff * t;
    }

    private static PositionHistoryComponent.StatsSnapshot lerpStats(
            PositionHistoryComponent.StatsSnapshot a,
            PositionHistoryComponent.StatsSnapshot b,
            float t) {
        return new PositionHistoryComponent.StatsSnapshot(
                a.health() + (b.health() - a.health()) * t,
                a.maxHealth() + (b.maxHealth() - a.maxHealth()) * t,
                a.stamina() + (b.stamina() - a.stamina()) * t,
                a.maxStamina() + (b.maxStamina() - a.maxStamina()) * t);
    }

    /**
     * Advances playback by {@code dt} seconds of wall time and returns the interpolated state, or {@code null} when done.
     *
     * @param dt delta seconds since last call
     * @return interpolated pose/stats, or {@code null} if playback finished
     */
    public InterpolatedState tick(float dt) {
        this.elapsedTime += dt;
        if (!(this.elapsedTime >= this.totalDurationSeconds) && !this.rewindPath.isEmpty()) {
            float progress = this.elapsedTime / this.totalDurationSeconds;
            progress = Math.min(1.0F, Math.max(0.0F, progress));
            float pathProgress = progress * (float) (this.rewindPath.size() - 1);
            int index = (int) pathProgress;
            float localProgress = pathProgress - (float) index;
            index = Math.min(index, this.rewindPath.size() - 2);
            if (index < 0) {
                index = 0;
                localProgress = 0.0F;
            }

            PositionHistoryComponent.TimestampedPosition current = this.rewindPath.get(index);
            PositionHistoryComponent.TimestampedPosition next = index + 1 < this.rewindPath.size() ? this.rewindPath.get(index + 1) : current;

            Vector3d position = Vector3d.lerp(current.position(), next.position(), localProgress);
            Vector3f rotation = lerpRotation(current.rotation(), next.rotation(), localProgress);
            PositionHistoryComponent.StatsSnapshot stats = lerpStats(current.stats(), next.stats(), localProgress);
            PositionHistoryComponent.MovementSnapshot movement = current.movement();
            this.currentPathIndex = index;
            return new InterpolatedState(position, rotation, movement, stats, progress);
        } else {
            return null;
        }
    }

    /**
     * Final pose when walking the path oldest-first (rewind endpoint).
     *
     * @return oldest sample on the path (rewind destination pose)
     */
    @Nonnull
    public PositionHistoryComponent.TimestampedPosition getDestination() {
        return this.rewindPath.getLast();
    }

    /**
     * Whether wall-clock playback has consumed the full duration.
     *
     * @return {@code true} when {@code elapsedTime >= totalDurationSeconds}
     */
    public boolean isComplete() {
        return this.elapsedTime >= this.totalDurationSeconds;
    }

    /**
     * Normalized elapsed time over {@link #getTotalDurationSeconds()}.
     *
     * @return playback progress in {@code [0, 1]}
     */
    public float getProgress() {
        return Math.min(1.0F, this.elapsedTime / this.totalDurationSeconds);
    }

    /**
     * Stored flight permission before rewind enabled flying.
     *
     * @return player's {@code canFly} before rewind forced flight on
     */
    public boolean getOriginalCanFly() {
        return this.originalCanFly;
    }

    /**
     * Stored flying state before rewind forced flying.
     *
     * @return whether the player was flying before rewind
     */
    public boolean getOriginalFlying() {
        return this.originalFlying;
    }

    /**
     * Real-time length of the rewind animation after speed scaling.
     *
     * @return wall-clock duration of the rewind animation ({@code rewindSeconds * speedMultiplier})
     */
    public float getTotalDurationSeconds() {
        return this.totalDurationSeconds;
    }

    public Ref<EntityStore> getTrackerOwner() {
        return this.trackerOwner;
    }

    /**
     * Duplicates path reference and playback fields for ECS clone semantics.
     *
     * @return copy preserving path and playback progress (for component cloning APIs)
     */
    @Nullable
    @Override
    public Component<EntityStore> clone() {
        RewindStateComponent cloned = new RewindStateComponent(
                this.rewindPath,
                this.startTick,
                this.totalDurationSeconds / this.speedMultiplier,
                this.speedMultiplier,
                originalCanFly,
                originalFlying,
                trackerOwner);
        cloned.currentPathIndex = this.currentPathIndex;
        cloned.elapsedTime = this.elapsedTime;
        return cloned;
    }

    public String toString() {
        float var10000 = this.getProgress();
        return "RewindingStateComponent{progress=" + var10000 + ", pathSize=" + this.rewindPath.size() + ", elapsed=" + this.elapsedTime + "/" + this.totalDurationSeconds + "}";
    }

    /**
     * Interpolated snapshot for one rewind tick.
     *
     * @param position   world position
     * @param rotation   body rotation
     * @param movement   movement flags from the current segment base sample
     * @param stats      interpolated health/stamina
     * @param progress   overall playback progress in {@code [0, 1]}
     */
    public record InterpolatedState(
            Vector3d position,
            Vector3f rotation,
            PositionHistoryComponent.MovementSnapshot movement,
            PositionHistoryComponent.StatsSnapshot stats,
            float progress
    ) {
    }
}
