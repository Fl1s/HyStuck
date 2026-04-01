package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import java.util.logging.Level;

public class CloneSpawnCounterComponent implements Component<EntityStore> {

    private int nextSpawnIndex = 0;
    private int maxValidIndex = Integer.MAX_VALUE;

    public void invalidateFrom(int fromIndex) {
        maxValidIndex = Math.min(maxValidIndex, fromIndex - 1);
    }

    public boolean isValidIndex(int spawnIndex) {
        return spawnIndex <= maxValidIndex;
    }

    public void reset() {
        maxValidIndex = Integer.MAX_VALUE;
        nextSpawnIndex = 0;
    }

    public int nextAndIncrement() {
        int current = nextSpawnIndex;
        nextSpawnIndex++;
        HyStuck.get().getLogger().at(Level.INFO).log("nextSpawnIndex: " + current + " -> " + nextSpawnIndex);
        return current;
    }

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