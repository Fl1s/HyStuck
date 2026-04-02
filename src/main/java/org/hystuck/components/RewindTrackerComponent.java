package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;

/**
 * Tracks how many rewinds are in flight for an entity (usually the instigating player).
 * {@link org.hystuck.service.RewindService} increments when a rewind is queued with a tracker owner;
 * {@link org.hystuck.systems.utils.RewindSystem} decrements when playback finishes.
 */
public class RewindTrackerComponent implements Component<EntityStore> {

    private int activeRewinds = 0;

    /**
     * @return plugin-registered type for this component
     */
    @Nonnull
    public static ComponentType<EntityStore, RewindTrackerComponent> getComponentType() {
        return HyStuck.get().getRewindTrackerComponentType();
    }

    /**
     * Increments the number of active rewinds attributed to this tracker.
     */
    public void increment() {
        activeRewinds++;
    }

    /**
     * Decrements the active rewind count, clamped at zero.
     */
    public void decrement() {
        activeRewinds = Math.max(0, activeRewinds - 1);
    }

    /**
     * @return {@code true} when no rewinds are still running
     */
    public boolean allComplete() {
        return activeRewinds == 0;
    }

    /**
     * Clears the active rewind count (for example reset on disconnect).
     */
    public void reset() {
        activeRewinds = 0;
    }

    @Nonnull
    @Override
    public Component<EntityStore> clone() {
        RewindTrackerComponent c = new RewindTrackerComponent();
        c.activeRewinds = this.activeRewinds;
        return c;
    }
}
