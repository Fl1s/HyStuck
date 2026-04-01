package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;

public class KillSubsequentClonesComponent implements Component<EntityStore> {

    private final Ref<EntityStore> ownerPlayerRef;
    private final int fromSpawnIndex;

    public KillSubsequentClonesComponent(@Nonnull Ref<EntityStore> ownerPlayerRef,
                                         int fromSpawnIndex) {
        this.ownerPlayerRef = ownerPlayerRef;
        this.fromSpawnIndex = fromSpawnIndex;
    }

    @Nonnull public Ref<EntityStore> getOwnerPlayerRef() { return ownerPlayerRef; }
    public int getFromSpawnIndex() { return fromSpawnIndex; }

    @Nonnull
    public static ComponentType<EntityStore, KillSubsequentClonesComponent> getComponentType() {
        return HyStuck.get().getKillSubsequentClonesComponentType();
    }

    @Nonnull
    @Override
    public Component<EntityStore> clone() {
        return new KillSubsequentClonesComponent(ownerPlayerRef, fromSpawnIndex);
    }
}