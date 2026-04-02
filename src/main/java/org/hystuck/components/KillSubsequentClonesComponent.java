package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;

/**
 * One-shot marker processed by {@link org.hystuck.systems.clones.KillSubsequentClonesSystem}: remove all clones
 * for {@link #getOwnerPlayerRef()} whose {@link CloneLineageComponent#getSpawnIndex()} is greater than
 * {@link #getFromSpawnIndex()}.
 */
public class KillSubsequentClonesComponent implements Component<EntityStore> {

    private final Ref<EntityStore> ownerPlayerRef;
    private final int fromSpawnIndex;

    /**
     * @param ownerPlayerRef player whose clone lineage is being trimmed
     * @param fromSpawnIndex clones with a strictly greater spawn index are removed
     */
    public KillSubsequentClonesComponent(@Nonnull Ref<EntityStore> ownerPlayerRef,
                                         int fromSpawnIndex) {
        this.ownerPlayerRef = ownerPlayerRef;
        this.fromSpawnIndex = fromSpawnIndex;
    }

    /**
     * @return plugin-registered type for this component
     */
    @Nonnull
    public static ComponentType<EntityStore, KillSubsequentClonesComponent> getComponentType() {
        return HyStuck.get().getKillSubsequentClonesComponentType();
    }

    /**
     * @return the player that owns the lineage being culled
     */
    @Nonnull
    public Ref<EntityStore> getOwnerPlayerRef() {
        return ownerPlayerRef;
    }

    /**
     * @return exclusive lower bound; clones with higher spawn indices are removed
     */
    public int getFromSpawnIndex() {
        return fromSpawnIndex;
    }

    @Nonnull
    @Override
    public Component<EntityStore> clone() {
        return new KillSubsequentClonesComponent(ownerPlayerRef, fromSpawnIndex);
    }
}