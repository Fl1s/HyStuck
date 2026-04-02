package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Per-player list of other player refs in radius (see {@link org.hystuck.systems.players.PlayerTargetingSystem}).
 */
public class NearbyPlayerComponent implements Component<EntityStore> {

    private final List<Ref<EntityStore>> nearbyPlayers = new ArrayList<>();

    /**
     * Creates an empty nearby-player list (repopulated each tick).
     */
    public NearbyPlayerComponent() {
    }

    /**
     * Plugin-registered {@link ComponentType} for this component.
     *
     * @return registered component type from {@link HyStuck}
     */
    @Nonnull
    public static ComponentType<EntityStore, NearbyPlayerComponent> getComponentType() {
        return HyStuck.get().getNearbyPlayerComponentType();
    }

    /**
     * Clears the list before repopulating for the current tick.
     */
    public void clear() {
        nearbyPlayers.clear();
    }

    /**
     * Adds another player ref within range (not necessarily excluding self; callers filter).
     *
     * @param ref other player within radius
     */
    public void add(@Nonnull Ref<EntityStore> ref) {
        nearbyPlayers.add(ref);
    }

    /**
     * Snapshot of collected player refs.
     *
     * @return unmodifiable view of nearby player refs
     */
    @Nonnull
    public List<Ref<EntityStore>> getPlayers() {
        return Collections.unmodifiableList(nearbyPlayers);
    }

    /**
     * @return copy with duplicated ref list
     */
    @Override
    public Component<EntityStore> clone() {
        NearbyPlayerComponent c = new NearbyPlayerComponent();
        c.nearbyPlayers.addAll(this.nearbyPlayers);
        return c;
    }
}
