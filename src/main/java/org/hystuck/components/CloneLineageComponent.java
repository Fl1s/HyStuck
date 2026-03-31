package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;

public class CloneLineageComponent implements Component<EntityStore> {

    private final Ref<EntityStore> ownerPlayerRef;
    private final int spawnIndex;

    public CloneLineageComponent(@Nonnull Ref<EntityStore> ownerPlayerRef, int spawnIndex) {
        this.ownerPlayerRef = ownerPlayerRef;
        this.spawnIndex = spawnIndex;
    }

    @Nonnull
    public Ref<EntityStore> getOwnerPlayerRef() { return ownerPlayerRef; }
    public int getSpawnIndex() { return spawnIndex; }

    @Nonnull
    public static ComponentType<EntityStore, CloneLineageComponent> getComponentType() {
        return HyStuck.get().getCloneLineageComponentType();
    }

    @Nonnull
    @Override
    public Component<EntityStore> clone() {
        return new CloneLineageComponent(ownerPlayerRef, spawnIndex);
    }
}