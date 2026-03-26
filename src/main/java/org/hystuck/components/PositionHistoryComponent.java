package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class PositionHistoryComponent implements Component<EntityStore> {
    private final Deque<TimestampedPosition> history;
    private long lastSampleTick;
    private final int sampleIntervalTicks;
    private final int maxHistorySeconds;
    private final int maxSamples;

    public PositionHistoryComponent() {
        this(1, 10);
    }

    public PositionHistoryComponent(int sampleIntervalTicks, int maxHistorySeconds) {
        this.history = new ArrayDeque<>();
        this.lastSampleTick = -1L;
        this.sampleIntervalTicks = sampleIntervalTicks;
        this.maxHistorySeconds = maxHistorySeconds;
        int samplesPerSecond = 30 / sampleIntervalTicks;
        this.maxSamples = maxHistorySeconds * samplesPerSecond;
    }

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

    @Nullable
    public List<TimestampedPosition> getRewindHistory(float seconds, long currentTick) {
        if (this.history.isEmpty()) return null;
        long targetTick = currentTick - (long) (seconds * 30.0F);
        List<TimestampedPosition> path = new ArrayList<>();
        for (TimestampedPosition p : this.history) {
            path.add(p.copy());
            if (p.tickNumber() <= targetTick) break;
        }
        return path.isEmpty() ? null : path;
    }

    @Nonnull
    public static ComponentType<EntityStore, PositionHistoryComponent> getComponentType() {
        return HyStuck.get().getPositionHistoryComponentType();
    }

    public void clearHistory() {
        this.history.clear();
        this.lastSampleTick = -1L;
    }

    public int getHistorySize() {
        return this.history.size();
    }

    public int getMaxHistorySeconds() {
        return this.maxHistorySeconds;
    }

    public boolean hasEnoughHistory(float seconds) {
        return this.getAvailableSeconds() >= seconds;
    }

    public float getAvailableSeconds() {
        if (this.history.size() < 2) return 0.0F;
        return (this.history.getFirst().tickNumber() - this.history.getLast().tickNumber()) / 30.0F;
    }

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
    public record MovementSnapshot(
            boolean onGround,
            boolean inFluid,
            boolean isSprinting,
            boolean isCrouching,
            boolean isIdle,
            boolean isFlying,
            boolean isClimbing,
            boolean isForcedCrouching,
            boolean isHorizontalIdle,
            boolean isFalling,
            boolean isJumping,
            boolean isMantling,
            boolean isMounting,
            boolean isRunning,
            boolean isSitting,
            boolean isSleeping,
            boolean isSliding,
            boolean isSwimJumping,
            boolean isSwimming,
            boolean isWalking
    ) {
        public static final MovementSnapshot DEFAULT = new MovementSnapshot(
                true, false, false, false, true,
                false, false, false, false, false,
                false, false, false, false, false,
                false, false, false, false, false
        );
    }

    public record StatsSnapshot(
            float health,
            float maxHealth,
            float stamina,
            float maxStamina
    ) {
        public static final StatsSnapshot DEFAULT = new StatsSnapshot(20.0F, 20.0F, 100.0F, 100.0F);
    }

    public record TimestampedPosition(
            Vector3d position,
            Vector3f rotation,
            Vector3d velocity,
            MovementSnapshot movement,
            StatsSnapshot stats,
            long tickNumber
    ) {
        public TimestampedPosition copy() {
            return new TimestampedPosition(
                    position.clone(), rotation.clone(), velocity.clone(),
                    movement, stats, tickNumber);
        }
    }
}