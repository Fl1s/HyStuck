package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

public class ParadoxCloneComponent implements Component<EntityStore> {

    private final List<PlayerRecordingComponent.Frame> frames;
    private int currentIndex = 0;
    private float timeAccumulator = 0.0F;

    private final long endTick;

    public ParadoxCloneComponent(@Nonnull List<PlayerRecordingComponent.Frame> frames, long endTick) {
        this.frames = frames;
        this.endTick = endTick;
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

    public boolean isFinished() {
        return currentIndex >= frames.size();
    }

    public long getEndTick() { return endTick; }
    public int getTotalFrames() { return frames.size(); }
    public int getCurrentIndex() { return currentIndex; }

    @Nonnull
    public static ComponentType<EntityStore, ParadoxCloneComponent> getComponentType() {
        return HyStuck.get().getParadoxCloneComponentType();
    }

    @Override
    public Component<EntityStore> clone() {
        return new ParadoxCloneComponent(this.frames, this.endTick);
    }
}
