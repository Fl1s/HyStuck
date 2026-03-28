package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

public class RewindStateComponent implements Component<EntityStore> {
    private static final float PI = (float) Math.PI;
    private static final float TWO_PI = ((float) (Math.PI * 2.0F));
    private final List<PositionHistoryComponent.TimestampedPosition> rewindPath;
    private final long startTick;
    private final float totalDurationSeconds;
    private final float speedMultiplier;
    private final boolean originalCanFly;
    private final boolean originalFlying;
    private int currentPathIndex = 0;
    private float elapsedTime = 0.0F;

    public RewindStateComponent(@Nonnull List<PositionHistoryComponent.TimestampedPosition> rewindPath,
                                long startTick,
                                float rewindSeconds,
                                float speedMultiplier,
                                boolean originalCanFly,
                                boolean originalFlying) {
        this.rewindPath = rewindPath;
        this.startTick = startTick;
        this.totalDurationSeconds = rewindSeconds * speedMultiplier;
        this.speedMultiplier = speedMultiplier;
        this.originalCanFly = originalCanFly;
        this.originalFlying = originalFlying;
    }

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

    @Nonnull
    public PositionHistoryComponent.TimestampedPosition getDestination() {
        return this.rewindPath.getLast();
    }

    public boolean isComplete() {
        return this.elapsedTime >= this.totalDurationSeconds;
    }

    public float getProgress() {
        return Math.min(1.0F, this.elapsedTime / this.totalDurationSeconds);
    }

    public long getStartTick() {
        return this.startTick;
    }

    public boolean getOriginalCanFly() {
        return this.originalCanFly;
    }
    public float getSpeedMultiplier() {
        return this.speedMultiplier;
    }

    public boolean getOriginalFlying() {
        return this.originalFlying;
    }

    public float getTotalDurationSeconds() {
        return this.totalDurationSeconds;
    }

    @Nullable
    @Override
    public Component<EntityStore> clone() {
        RewindStateComponent cloned = new RewindStateComponent(
                this.rewindPath,
                this.startTick,
                this.totalDurationSeconds / this.speedMultiplier,
                this.speedMultiplier,
                originalCanFly,
                originalFlying);
        cloned.currentPathIndex = this.currentPathIndex;
        cloned.elapsedTime = this.elapsedTime;
        return cloned;
    }

    public String toString() {
        float var10000 = this.getProgress();
        return "RewindingStateComponent{progress=" + var10000 + ", pathSize=" + this.rewindPath.size() + ", elapsed=" + this.elapsedTime + "/" + this.totalDurationSeconds + "}";
    }

    public record InterpolatedState(
            Vector3d position,
            Vector3f rotation,
            PositionHistoryComponent.MovementSnapshot movement,
            PositionHistoryComponent.StatsSnapshot stats,
            float progress
    ) {
    }
}
