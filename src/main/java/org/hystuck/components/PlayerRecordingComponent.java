package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class PlayerRecordingComponent implements Component<EntityStore> {

    private final Deque<Frame> frames;
    private long lastSampleTick = -1L;

    private final int sampleIntervalTicks;
    private final int maxFrames;

    public PlayerRecordingComponent(int sampleIntervalTicks, int maxHistorySeconds) {
        this.sampleIntervalTicks = sampleIntervalTicks;
        this.maxFrames = maxHistorySeconds * (30 / sampleIntervalTicks);
        this.frames = new ArrayDeque<>(this.maxFrames);
    }

    public boolean maybeSample(long currentTick,
                               @Nonnull Vector3d position,
                               @Nonnull Vector3f rotation,
                               boolean onGround,
                               boolean sprinting,
                               boolean crouching,
                               boolean idle,
                               boolean flying,
                               boolean climbing,
                               boolean forcedCrouching,
                               boolean horizontalIdle,
                               boolean falling,
                               boolean jumping,
                               boolean mantling,
                               boolean mounting,
                               boolean running,
                               boolean sitting,
                               boolean sleeping,
                               boolean sliding,
                               boolean swimJumping,
                               boolean swimming,
                               boolean walking) {
        if (lastSampleTick >= 0 && currentTick - lastSampleTick < sampleIntervalTicks) {
            return false;
        }
        if (frames.size() >= maxFrames) {
            frames.removeFirst();
        }
        frames.addLast(new Frame(
                position.clone(),
                rotation.clone(),
                onGround,
                sprinting,
                crouching,
                idle,
                flying,
                climbing,
                forcedCrouching,
                horizontalIdle,
                falling,
                jumping,
                mantling,
                mounting,
                running,
                sitting,
                sleeping,
                sliding,
                swimJumping,
                swimming,
                walking,
                currentTick
        ));
        lastSampleTick = currentTick;
        return true;
    }

    @Nonnull
    public List<Frame> extractPlaybackFrames(float seconds, long currentTick) {
        long cutoffTick = currentTick - (long)(seconds * 30.0F);
        List<Frame> result = new ArrayList<>();
        for (Frame f : frames) {
            if (f.tickNumber() >= cutoffTick) {
                result.add(f);
            }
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

    @Nonnull
    public static ComponentType<EntityStore, PlayerRecordingComponent> getComponentType() {
        return HyStuck.get().getPlayerRecordingComponentType();
    }

    @Override
    public Component<EntityStore> clone() {
        PlayerRecordingComponent c = new PlayerRecordingComponent(sampleIntervalTicks, 0);
        c.frames.addAll(this.frames);
        c.lastSampleTick = this.lastSampleTick;
        return c;
    }

    public record Frame(
            Vector3d position,
            Vector3f rotation,
            boolean onGround,
            boolean sprinting,
            boolean crouching,
            boolean idle,
            boolean flying,
            boolean climbing,
            boolean forcedCrouching,
            boolean horizontalIdle,
            boolean falling,
            boolean jumping,
            boolean mantling,
            boolean mounting,
            boolean running,
            boolean sitting,
            boolean sleeping,
            boolean sliding,
            boolean swimJumping,
            boolean swimming,
            boolean walking,
            long tickNumber
    ) {}
}
