package org.hystuck.components;


import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.GameConstants;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Per-player list of mob entity refs within {@link GameConstants#NEARBY_RADIUS_BLOCKS}
 * (filled by {@link org.hystuck.systems.mobs.MobTargetingSystem}).
 */
public class NearbyMobComponent implements Component<EntityStore> {

    private final List<Ref<EntityStore>> nearbyMobs = new ArrayList<>();

    /**
     * Creates an empty nearby list (filled each tick by targeting).
     */
    public NearbyMobComponent() {
    }

    /**
     * Plugin-registered {@link ComponentType} for this component.
     *
     * @return registered component type from {@link HyStuck}
     */
    @Nonnull
    public static ComponentType<EntityStore, NearbyMobComponent> getComponentType() {
        return HyStuck.get().getNearbyMobComponentType();
    }

    /**
     * Clears the list before repopulating for the current tick.
     */
    public void clearMobs() {
        nearbyMobs.clear();
    }

    /**
     * Adds a mob ref within range of the owning player.
     *
     * @param ref mob entity within radius
     */
    public void addMob(@Nonnull Ref<EntityStore> ref) {
        nearbyMobs.add(ref);
    }

    /**
     * Snapshot of collected mob refs.
     *
     * @return unmodifiable view of mob refs collected for this tick
     */
    @Nonnull
    public List<Ref<EntityStore>> getNearbyMobs() {
        return Collections.unmodifiableList(nearbyMobs);
    }

    /**
     * Whether any mob refs were collected this tick.
     *
     * @return {@code true} if at least one mob ref is present
     */
    public boolean hasMobs() {
        return !nearbyMobs.isEmpty();
    }

    /**
     * @return copy sharing the same ref list content
     */
    @Override
    public Component<EntityStore> clone() {
        NearbyMobComponent cloned = new NearbyMobComponent();
        cloned.nearbyMobs.addAll(this.nearbyMobs);
        return cloned;
    }
}
