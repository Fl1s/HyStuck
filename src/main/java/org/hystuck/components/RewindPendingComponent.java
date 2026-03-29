package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;

public class RewindPendingComponent implements Component<EntityStore> {

    private final float rewindSeconds;

    public RewindPendingComponent(float rewindSeconds) {
        this.rewindSeconds = rewindSeconds;
    }

    @Nonnull
    public static ComponentType<EntityStore, RewindPendingComponent> getComponentType() {
        return HyStuck.get().getRewindPendingComponentType();
    }

    public float getRewindSeconds() {
        return rewindSeconds;
    }

    @Nonnull
    @Override
    public Component<EntityStore> clone() {
        RewindPendingComponent cloned = new RewindPendingComponent(this.rewindSeconds);
        return cloned;
    }
}
