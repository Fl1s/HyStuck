package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;

public class CloneSpawnCounterComponent implements Component<EntityStore> {

    private int nextSpawnIndex = 0;

    public int nextAndIncrement() { return nextSpawnIndex++; }
    public int getCurrent() { return nextSpawnIndex; }

    @Nonnull
    public static ComponentType<EntityStore, CloneSpawnCounterComponent> getComponentType() {
        return HyStuck.get().getCloneSpawnCounterComponentType();
    }

    @Nonnull
    @Override
    public Component<EntityStore> clone() {
        CloneSpawnCounterComponent c = new CloneSpawnCounterComponent();
        c.nextSpawnIndex = this.nextSpawnIndex;
        return c;
    }
}