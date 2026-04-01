package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.GameConstants;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Replays recorded {@link PlayerRecordingComponent.Frame} samples over wall-clock time.
 * Frame index advances when playback time crosses sample boundaries ({@code playbackTime / secondsPerSample}).
 */
public class CloneComponent implements Component<EntityStore> {
    private final List<PlayerRecordingComponent.Frame> frames;
    private final long endTick;
    private final float secondsPerSample;
    private final float duration;
    private float playbackTime = 0.0F;
    private float lastPlaybackTime = 0.0F;
    private int lastIndex = -1;
    private boolean droppedItems = false;
    @Nullable
    private PlayerRecordingComponent.Frame previousFrame = null;

    @Nullable
    public PlayerRecordingComponent.Frame getPreviousFrame() {
        return previousFrame;
    }


    /**
     * Builds playback state from an ordered frame list and sampling interval.
     *
     * @param frames              ordered frames to play back (non-empty)
     * @param endTick             server tick when recording was considered complete (spawn metadata)
     * @param sampleIntervalTicks ticks between recorded samples (same as plugin sample interval)
     */
    public CloneComponent(@Nonnull List<PlayerRecordingComponent.Frame> frames,
                          long endTick,
                          int sampleIntervalTicks) {

        this.endTick = endTick;
        this.frames = List.copyOf(frames);

        this.secondsPerSample = sampleIntervalTicks / (float) GameConstants.TICKS_PER_SECOND;
        long first = frames.getFirst().tickNumber();
        long last = frames.getLast().tickNumber();
        this.duration = GameConstants.tickDeltaToSeconds(last - first);
    }

    /**
     * Plugin-registered {@link ComponentType} for this component.
     *
     * @return registered component type from {@link HyStuck}
     */
    @Nonnull
    public static ComponentType<EntityStore, CloneComponent> getComponentType() {
        return HyStuck.get().getParadoxCloneComponentType();
    }

    /**
     * Steps playback and returns a new frame when the sample index advances.
     *
     * @param dt delta seconds since last tick
     * @return the frame for the current sample index when the index changes; {@code null} if unchanged or finished
     */
    @Nullable
    public PlayerRecordingComponent.Frame advance(float dt) {
        if (frames.isEmpty()) return null;
        if (secondsPerSample <= 0f) return null;
        lastPlaybackTime = playbackTime;
        playbackTime += dt;

        int index = (int) (playbackTime / secondsPerSample);
        if (index < 0) index = 0;
        if (index >= frames.size()) index = frames.size() - 1;

        if (index != lastIndex) {
            previousFrame = (lastIndex >= 0 && lastIndex < frames.size())
                    ? frames.get(lastIndex)
                    : null;

            lastIndex = index;
            return frames.get(index);
        }

        return null;
    }

    /**
     * Moves playback backward and clears the last emitted sample index so {@link #advance(float)} can re-emit.
     *
     * @param seconds amount of playback time to subtract before reset behavior
     */
    public void rewind(float seconds) {
        playbackTime = Math.max(0.0F, playbackTime - seconds);
        lastPlaybackTime = playbackTime;
        lastIndex = -1;
        playbackTime = 0;
    }

    public boolean hasDroppedItems() {
        return droppedItems;
    }

    public void setDroppedItems(boolean v) {
        droppedItems = v;
    }

    @Nullable
    public PlayerRecordingComponent.Frame getLastFrame() {
        return frames.isEmpty() ? null : frames.getLast();
    }

    public PlayerRecordingComponent.Frame getCurrentFrame(){
        if (frames.isEmpty()) return null;
        int index = (int) (playbackTime / secondsPerSample);
        if (index < 0) index = 0;
        if (index >= frames.size()) index = frames.size() - 1;
        return frames.get(index);
    }

//    public void setLastFrame(PlayerRecordingComponent.Frame lastFrame) {
//        frames.set(frames.size() - 1, lastFrame);
//    }

    /**
     * Whether wall-clock playback has reached the end of the derived span.
     *
     * @return {@code true} when playback time reached the derived {@link #duration}
     */
    public boolean isFinished() {
        return playbackTime >= duration;
    }

    /**
     * Duplicates frames and playback cursor state.
     *
     * @return copy with duplicated frame list and copied playback fields
     */
    @Override
    public Component<EntityStore> clone() {
        CloneComponent copy = new CloneComponent(
                new ArrayList<>(this.frames),
                this.endTick,
                (int) (secondsPerSample * (float) GameConstants.TICKS_PER_SECOND)
        );
        copy.playbackTime = this.playbackTime;
        copy.lastPlaybackTime = this.lastPlaybackTime;
        copy.lastIndex = this.lastIndex;
        return copy;
    }
}
