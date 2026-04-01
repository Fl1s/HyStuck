package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;

/**
 * Queues paradox clone spawn on the caster after all active rewinds finish.
 * {@link org.hystuck.systems.utils.RewindCompletionSystem} consumes this when {@link RewindTrackerComponent} reports
 * all rewinds complete.
 */
public class RewindPendingComponent implements Component<EntityStore> {

    private final float rewindSeconds;

    /**
     * Marks how long the paradox clone should replay once rewinds finish.
     *
     * @param rewindSeconds duration passed to paradox clone spawn after rewinds complete
     */
    public RewindPendingComponent(float rewindSeconds) {
        this.rewindSeconds = rewindSeconds;
    }

    /**
     * Plugin-registered {@link ComponentType} for this component.
     *
     * @return registered component type from {@link HyStuck}
     */
    @Nonnull
    public static ComponentType<EntityStore, RewindPendingComponent> getComponentType() {
        return HyStuck.get().getRewindPendingComponentType();
    }

    /**
     * Duration passed to {@link org.hystuck.service.CloneService#spawnClone} when the clone is spawned.
     *
     * @return queued rewind duration for clone playback
     */
    public float getRewindSeconds() {
        return rewindSeconds;
    }

    /**
     * @return component with the same duration
     */
    @Nonnull
    @Override
    public Component<EntityStore> clone() {
        RewindPendingComponent cloned = new RewindPendingComponent(this.rewindSeconds);
        return cloned;
    }
}
