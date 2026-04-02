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
 * Per-player list of clone entity refs in radius ({@link org.hystuck.systems.clones.CloneTargetingSystem}).
 */
public class NearbyCloneComponent implements Component<EntityStore> {

    private final List<Ref<EntityStore>> nearbyClones = new ArrayList<>();

    /**
     * Creates an empty nearby-clone list (repopulated each tick).
     */
    public NearbyCloneComponent() {
    }

    /**
     * Plugin-registered {@link ComponentType} for this component.
     *
     * @return registered component type from {@link HyStuck}
     */
    @Nonnull
    public static ComponentType<EntityStore, NearbyCloneComponent> getComponentType() {
        return HyStuck.get().getNearbyCloneComponentType();
    }

    /**
     * Clears the list before repopulating for the current tick.
     */
    public void clear() {
        nearbyClones.clear();
    }

    /**
     * Adds a clone ref within range of the owning player.
     *
     * @param ref clone entity within radius
     */
    public void add(@Nonnull Ref<EntityStore> ref) {
        nearbyClones.add(ref);
    }

    /**
     * Snapshot of collected clone refs.
     *
     * @return unmodifiable view of nearby clone refs
     */
    @Nonnull
    public List<Ref<EntityStore>> getClones() {
        return Collections.unmodifiableList(nearbyClones);
    }

    /**
     * Whether any clone refs were collected this tick.
     *
     * @return {@code true} if at least one clone ref is present
     */
    public boolean hasClones() {
        return !nearbyClones.isEmpty();
    }

    /**
     * Alias of {@link #getClones()} for call sites that prefer the {@code Nearby*} naming.
     *
     * @return same data as {@link #getClones()} (alternate accessor name)
     */
    @Nonnull
    public List<Ref<EntityStore>> getNearbyClones() {
        return Collections.unmodifiableList(nearbyClones);
    }

    /**
     * @return copy with duplicated ref list
     */
    @Override
    public Component<EntityStore> clone() {
        NearbyCloneComponent c = new NearbyCloneComponent();
        c.nearbyClones.addAll(this.nearbyClones);
        return c;
    }
}
