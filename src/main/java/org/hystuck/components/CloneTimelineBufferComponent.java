package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class CloneTimelineBufferComponent implements Component<EntityStore> {

    public static final int MAX_ENTRIES = 32;

    public record TimelineEntry(
            long startTick,
            long endTick,
            @Nonnull List<PlayerRecordingComponent.Frame> frames,
            int sampleIntervalTicks
    ) {}

    private final Deque<TimelineEntry> entries = new ArrayDeque<>();

    public void record(long startTick, long endTick,
                       @Nonnull List<PlayerRecordingComponent.Frame> frames,
                       int sampleInterval) {
        while (entries.size() >= MAX_ENTRIES) {
            entries.removeFirst();
        }
        entries.addLast(new TimelineEntry(startTick, endTick,
                new ArrayList<>(frames), sampleInterval));
    }

    @Nonnull
    public List<TimelineEntry> findOverlapping(long rewindStartTick, long currentTick) {
        List<TimelineEntry> result = new ArrayList<>();
        for (TimelineEntry e : entries) {
            if (e.startTick() < currentTick && e.endTick() > rewindStartTick) {
                result.add(e);
            }
        }
        return result;
    }
    @Nonnull
    public List<TimelineEntry> getAll() {
        return new ArrayList<>(entries);
    }

    @Nonnull
    public static ComponentType<EntityStore, CloneTimelineBufferComponent> getComponentType() {
        return HyStuck.get().getCloneTimelineBufferComponentType();
    }

    @Nonnull
    @Override
    public Component<EntityStore> clone() {
        CloneTimelineBufferComponent c = new CloneTimelineBufferComponent();
        c.entries.addAll(this.entries);
        return c;
    }
}