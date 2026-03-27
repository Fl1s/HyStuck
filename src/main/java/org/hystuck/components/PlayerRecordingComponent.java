package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class PlayerRecordingComponent implements Component<EntityStore> {

    private final Deque<Frame> frames;
    private final Deque<TimestampedAction> actionHistory = new ArrayDeque<>();
    private final int sampleIntervalTicks;
    private final int maxFrames;
    private long lastSampleTick = -1L;
    private long lastExtractionEndTick = Long.MIN_VALUE;

    public PlayerRecordingComponent(int sampleIntervalTicks, int maxHistorySeconds) {
        this.sampleIntervalTicks = sampleIntervalTicks;
        this.maxFrames = maxHistorySeconds * (30 / sampleIntervalTicks);
        this.frames = new ArrayDeque<>(this.maxFrames);
    }

    @Nonnull
    public static ComponentType<EntityStore, PlayerRecordingComponent> getComponentType() {
        return HyStuck.get().getPlayerRecordingComponentType();
    }

    public boolean maybeSample(long currentTick,
                               @Nonnull Vector3d position,
                               @Nonnull Vector3f rotation,
                               @Nonnull Vector3f headRotation,
                               boolean onGround,
                               boolean inFluid,
                               boolean sprinting,
                               boolean crouching,
                               boolean idle,
                               boolean falling,
                               float health,
                               float maxHealth,
                               float stamina,
                               float maxStamina,
                               ItemStack heldItem,
                               boolean jumping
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
                inFluid,
                sprinting,
                crouching,
                idle,
                falling,
                jumping,
                health,
                maxHealth,
                stamina,
                maxStamina,
                heldItem,
                currentTick
        ));
        lastSampleTick = currentTick;
        return true;
    }

    @Nonnull
    public List<Frame> extractPlaybackFrames(float seconds, long currentTick) {
        long cutoffTick = currentTick - (long) (seconds * 30.0F);
        List<Frame> result = new ArrayList<>();
        for (Frame f : frames) {
            if (f.tickNumber() >= cutoffTick && f.tickNumber() > lastExtractionEndTick) {
                result.add(f);
            }
        }
        if (!result.isEmpty()) {
            lastExtractionEndTick = currentTick;
        }
        return result;
    }

    public float getAvailableSeconds() {
        if (frames.size() < 2) return 0.0F;
        return (frames.getLast().tickNumber() - frames.getFirst().tickNumber()) / 30.0F;
    }

    public boolean hasEnoughHistory(float seconds) {
        return getAvailableSeconds() >= seconds;
    }

    @Override
    public Component<EntityStore> clone() {
        PlayerRecordingComponent c = new PlayerRecordingComponent(sampleIntervalTicks, 0);
        c.frames.addAll(this.frames);
        c.lastSampleTick = this.lastSampleTick;
        c.lastExtractionEndTick = this.lastExtractionEndTick;
        return c;
    }

    public void recordAction(long currentTick, @Nonnull ActionEvent event) {
        long cutoff = currentTick - ((long) maxFrames * sampleIntervalTicks);
        while (!actionHistory.isEmpty() && actionHistory.peekFirst().tickNumber() < cutoff) {
            actionHistory.removeFirst();
        }
        actionHistory.addLast(new TimestampedAction(currentTick, event));
    }

    @Nonnull
    public List<TimestampedAction> extractActions(long fromTick, long toTick) {
        List<TimestampedAction> result = new ArrayList<>();
        for (TimestampedAction a : actionHistory) {
            if (a.tickNumber() >= fromTick && a.tickNumber() <= toTick) {
                result.add(a);
            }
        }
        return result;
    }

    public sealed interface ActionEvent {

        record MeleeAttack(
                @Nonnull Vector3f direction,
                @Nullable String targetEntityId
        ) implements ActionEvent {
        }

        record ItemUse(
                @Nonnull String interactionId,
                float chargeSeconds
        ) implements ActionEvent {
        }

        record Block() implements ActionEvent {
        }
    }

    public record Frame(
            Vector3d position,
            Vector3f rotation,
            Vector3f headRotation,
            boolean onGround,
            boolean inFluid,
            boolean isSprinting,
            boolean isCrouching,
            boolean isIdle,
            boolean isFalling,
            boolean isJumping,
            float health,
            float maxHealth,
            float stamina,
            float maxStamina,
            @Nullable ItemStack heldItem,
            long tickNumber
    ) {
    }

    public record TimestampedAction(
            long tickNumber,
            @Nonnull ActionEvent event) {

    }
}
