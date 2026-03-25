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
        this(3, 60);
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
        } else {
            this.history.addFirst(
                    new TimestampedPosition(
                            position.clone(), rotation.clone(), velocity.clone(),
                            movement, stats, currentTick));
            this.lastSampleTick = currentTick;

            while (this.history.size() > maxSamples) {
                this.history.removeLast();
            }
            return true;
        }
    }

    @Nullable
    public List<TimestampedPosition> getRewindHistory(float seconds, long currentTick) {
        if (this.history.isEmpty()) {
            return null;
        } else {
            long targetTick = currentTick - (long) (seconds * 30.0F);
            List<TimestampedPosition> path = new ArrayList<>();

            for (TimestampedPosition position : this.history) {
                path.add(position.copy());
                if (position.tickNumber() <= targetTick) {
                    break;
                }
            }
            return path.isEmpty() ? null : path;
        }
    }

    @Nonnull
    public static ComponentType<EntityStore, PositionHistoryComponent> componentType() {
        return HyStuck.get().getPositionHistoryComponentComponentType();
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
        if (this.history.isEmpty()) {
            return 0.0F;
        } else if (this.history.size() == 1) {
            return 0.0F;
        } else {
            long oldestTick = this.history.getLast().tickNumber();
            long newestTick = this.history.getFirst().tickNumber();
            return (newestTick - oldestTick) / 30.0F;
        }
    }


    @Nonnull
    public Component<EntityStore> clone() {
        PositionHistoryComponent cloned = new PositionHistoryComponent(this.history.size(), this.maxHistorySeconds);

        for (TimestampedPosition position : this.history) {
            cloned.history.addLast(position);
        }

        cloned.lastSampleTick = this.lastSampleTick;
        return cloned;
    }

    @Override
    public String toString() {
        int var10000 = this.history.size();
        return "PositionHistoryComponent{size=" + var10000 + ", maxSamples=" + this.maxSamples + "}";
    }

    public static record MovementSnapshot(
            boolean onGround,
            boolean inFluid,
            boolean isSprinting,
            boolean isCrouching
    ) {
        public static final MovementSnapshot DEFAULT = new MovementSnapshot(true, true, false, false);
    }

    public static record StatsSnapshot(
            float health,
            float maxHealth,
            float stamina,
            float maxStamina
    ) {
        public static final StatsSnapshot DEFAULT = new StatsSnapshot(20.0F, 20.0F, 100.0F, 100.0F);
    }

    public static record TimestampedPosition(
            Vector3d position,
            Vector3f rotation,
            Vector3d velocity,
            MovementSnapshot movement,
            StatsSnapshot stats,
            long tickNumber) {
        public TimestampedPosition copy() {
            return new TimestampedPosition(this.position.clone(), this.rotation.clone(), this.velocity.clone(), this.movement, this.stats, this.tickNumber);
        }
    }
}
