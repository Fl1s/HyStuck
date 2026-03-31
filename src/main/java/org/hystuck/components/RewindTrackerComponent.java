package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;

public class RewindTrackerComponent implements Component<EntityStore> {

    private int activeRewinds = 0;

    public void increment() { activeRewinds++; }
    public void decrement() { activeRewinds = Math.max(0, activeRewinds - 1); }
    public boolean allComplete() { return activeRewinds == 0; }
    public void reset() { activeRewinds = 0; }

    @Nonnull
    public static ComponentType<EntityStore, RewindTrackerComponent> getComponentType() {
        return HyStuck.get().getRewindTrackerComponentType();
    }

    @Nonnull
    @Override
    public Component<EntityStore> clone() {
        RewindTrackerComponent c = new RewindTrackerComponent();
        c.activeRewinds = this.activeRewinds;
        return c;
    }
}
