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

public class NearbyCloneComponent implements Component<EntityStore> {

    private final List<Ref<EntityStore>> nearbyClones = new ArrayList<>();

    @Nonnull
    public static ComponentType<EntityStore, NearbyCloneComponent> getComponentType() {
        return HyStuck.get().getNearbyCloneComponentType();
    }

    public void clear() {
        nearbyClones.clear();
    }

    public void add(@Nonnull Ref<EntityStore> ref) {
        nearbyClones.add(ref);
    }

    @Nonnull
    public List<Ref<EntityStore>> getClones() {
        return Collections.unmodifiableList(nearbyClones);
    }

    public boolean hasClones() {
        return !nearbyClones.isEmpty();
    }

    @Nonnull
    public List<Ref<EntityStore>> getNearbyClones() {
        return Collections.unmodifiableList(nearbyClones);
    }

    @Override
    public Component<EntityStore> clone() {
        NearbyCloneComponent c = new NearbyCloneComponent();
        c.nearbyClones.addAll(this.nearbyClones);
        return c;
    }
}
