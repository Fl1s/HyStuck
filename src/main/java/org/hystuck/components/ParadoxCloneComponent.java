package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public class ParadoxCloneComponent implements Component<EntityStore> {

    private final List<PlayerRecordingComponent.Frame> frames;
    private final List<PlayerRecordingComponent.TimestampedAction> actions;
    private final long endTick;
    private int currentIndex = 0;
    private float timeAccumulator = 0.0F;
    private long currentPlaybackTick;

    public ParadoxCloneComponent(@Nonnull List<PlayerRecordingComponent.Frame> frames,
                                 @Nonnull List<PlayerRecordingComponent.TimestampedAction> actions,
                                 long endTick) {
        this.frames = frames;
        this.actions = actions;
        this.endTick = endTick;
        this.currentPlaybackTick = frames.isEmpty() ? 0 : frames.get(0).tickNumber();
    }

    @Nonnull
    public static ComponentType<EntityStore, ParadoxCloneComponent> getComponentType() {
        return HyStuck.get().getParadoxCloneComponentType();
    }

    @Nullable
    public PlayerRecordingComponent.Frame advance(float dt, int sampleIntervalTicks) {
        if (isFinished()) return null;

        float ticksPerSecond = 30.0F;
        float secondsPerSample = sampleIntervalTicks / ticksPerSecond;

        timeAccumulator += dt;
        if (timeAccumulator >= secondsPerSample) {
            timeAccumulator -= secondsPerSample;
            PlayerRecordingComponent.Frame frame = frames.get(currentIndex);
            currentIndex++;
            return frame;
        }
        return null;
    }

    @Nonnull
    public List<PlayerRecordingComponent.ActionEvent> pollActions(long newPlaybackTick) {
        List<PlayerRecordingComponent.ActionEvent> result = new ArrayList<>();
        for (PlayerRecordingComponent.TimestampedAction a : actions) {
            if (a.tickNumber() > currentPlaybackTick && a.tickNumber() <= newPlaybackTick) {
                result.add(a.event());
            }
        }
        currentPlaybackTick = newPlaybackTick;
        return result;
    }

    public boolean isFinished() {
        return currentIndex >= frames.size();
    }

    public long getEndTick() {
        return endTick;
    }

    public int getTotalFrames() {
        return frames.size();
    }

    public int getCurrentIndex() {
        return currentIndex;
    }

    @Override
    public Component<EntityStore> clone() {
        ParadoxCloneComponent copy = new ParadoxCloneComponent(
                new ArrayList<>(this.frames), new ArrayList<>(this.actions), this.endTick);
        copy.currentIndex = this.currentIndex;
        copy.timeAccumulator = this.timeAccumulator;
        return copy;
    }
}
