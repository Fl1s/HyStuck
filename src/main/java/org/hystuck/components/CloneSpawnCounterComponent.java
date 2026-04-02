package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import java.util.logging.Level;

/**
 * Per-player monotonic clone spawn index with optional invalidation. When timeline changes invalidate past spawns,
 * indices above the cutoff are rejected by {@link #isValidIndex(int)}.
 */
public class CloneSpawnCounterComponent implements Component<EntityStore> {

    private int nextSpawnIndex = 0;
    private int maxValidIndex = Integer.MAX_VALUE;

    /**
     * @return plugin-registered type for this component
     */
    @Nonnull
    public static ComponentType<EntityStore, CloneSpawnCounterComponent> getComponentType() {
        return HyStuck.get().getCloneSpawnCounterComponentType();
    }

    /**
     * Marks spawn indices at or above {@code fromIndex} as invalid (for example after a paradox-correcting rewind).
     *
     * @param fromIndex lowest spawn index that should no longer be considered valid
     */
    public void invalidateFrom(int fromIndex) {
        maxValidIndex = Math.min(maxValidIndex, fromIndex - 1);
    }

    /**
     * @param spawnIndex index to validate against the current {@link #invalidateFrom(int)} window
     * @return {@code false} if spawn index is past the allowed maximum
     */
    public boolean isValidIndex(int spawnIndex) {
        return spawnIndex <= maxValidIndex;
    }

    /**
     * Resets the next index and clears invalidation.
     */
    public void reset() {
        maxValidIndex = Integer.MAX_VALUE;
        nextSpawnIndex = 0;
    }

    /**
     * @return the current spawn index and advances the counter for the next clone
     */
    public int nextAndIncrement() {
        int current = nextSpawnIndex;
        nextSpawnIndex++;
        HyStuck.get().getLogger().at(Level.INFO).log("nextSpawnIndex: " + current + " -> " + nextSpawnIndex);
        return current;
    }

    /**
     * @return the next index that would be assigned (without incrementing)
     */
    public int getCurrent() {
        return nextSpawnIndex;
    }

    /**
     * Shallow copy for ECS cloning. Copies {@code nextSpawnIndex} only; invalidation from {@link #invalidateFrom(int)}
     * is not preserved.
     */
    @Nonnull
    @Override
    public Component<EntityStore> clone() {
        CloneSpawnCounterComponent c = new CloneSpawnCounterComponent();
        c.nextSpawnIndex = this.nextSpawnIndex;
        return c;
    }
}