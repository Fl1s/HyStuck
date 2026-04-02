package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;

/**
 * Binds a paradox clone entity to its owning player and the spawn order index used for lineage rules
 * ({@link KillSubsequentClonesComponent}, etc.).
 */
public class CloneLineageComponent implements Component<EntityStore> {

    private final Ref<EntityStore> ownerPlayerRef;
    private final int spawnIndex;

    /**
     * @param ownerPlayerRef player who spawned this clone
     * @param spawnIndex     monotonic index from {@link CloneSpawnCounterComponent}
     */
    public CloneLineageComponent(@Nonnull Ref<EntityStore> ownerPlayerRef, int spawnIndex) {
        this.ownerPlayerRef = ownerPlayerRef;
        this.spawnIndex = spawnIndex;
    }

    /**
     * @return plugin-registered type for this component
     */
    @Nonnull
    public static ComponentType<EntityStore, CloneLineageComponent> getComponentType() {
        return HyStuck.get().getCloneLineageComponentType();
    }

    /**
     * @return the player entity this clone belongs to
     */
    @Nonnull
    public Ref<EntityStore> getOwnerPlayerRef() {
        return ownerPlayerRef;
    }

    /**
     * @return spawn order index for this clone
     */
    public int getSpawnIndex() {
        return spawnIndex;
    }

    @Nonnull
    @Override
    public Component<EntityStore> clone() {
        return new CloneLineageComponent(ownerPlayerRef, spawnIndex);
    }
}