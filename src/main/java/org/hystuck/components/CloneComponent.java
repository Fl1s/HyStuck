package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public class CloneComponent implements Component<EntityStore> {
    private final List<PlayerRecordingComponent.Frame> frames;
    private final long endTick;
    private final float secondsPerSample;
    private final float duration;
    private float playbackTime = 0.0F;
    private float lastPlaybackTime = 0.0F;
    private int lastIndex = -1;

    public CloneComponent(@Nonnull List<PlayerRecordingComponent.Frame> frames,
                          long endTick,
                          int sampleIntervalTicks) {

        this.frames = frames;
        this.endTick = endTick;

        float ticksPerSecond = 30.0F;
        this.secondsPerSample = sampleIntervalTicks / ticksPerSecond;
        long first = frames.getFirst().tickNumber();
        long last = frames.getLast().tickNumber();
        this.duration = (last - first) / 30.0f;
    }

    @Nonnull
    public static ComponentType<EntityStore, CloneComponent> getComponentType() {
        return HyStuck.get().getParadoxCloneComponentType();
    }

    @Nullable
    public PlayerRecordingComponent.Frame advance(float dt) {
        if (isFinished()) return null;

        lastPlaybackTime = playbackTime;
        playbackTime += dt;

        if (playbackTime >= duration) {
            playbackTime = duration;
            return null;
        }

        int index = (int) (playbackTime / secondsPerSample);

        if (index != lastIndex) {
            lastIndex = index;
            return frames.get(index);
        }
        return null;
    }

    public void rewind(float seconds) {
        playbackTime = Math.max(0.0F, playbackTime - seconds);
        lastPlaybackTime = playbackTime;
        lastIndex = -1;
        playbackTime = 0.0F;
    }

    private int tickToIndex(long tick) {
        float ticksPerSecond = 30.0F;
        float time = tick / ticksPerSecond;
        return (int) (time / secondsPerSample);
    }

    public boolean isFinished() {
        return playbackTime >= duration;
    }

    public long getEndTick() {
        return endTick;
    }

    public int getTotalFrames() {
        return frames.size();
    }

    public float getPlaybackTime() {
        return playbackTime;
    }
    public List<PlayerRecordingComponent.Frame> getFrames() {
        return frames;
    }

    @Override
    public Component<EntityStore> clone() {
        CloneComponent copy = new CloneComponent(
                new ArrayList<>(this.frames),
                this.endTick,
                (int) (secondsPerSample * 30.0F)
        );
        copy.playbackTime = this.playbackTime;
        copy.lastPlaybackTime = this.lastPlaybackTime;
        return copy;
    }
}
