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

public class MobTargetComponent implements Component<EntityStore> {

    private final List<Ref<EntityStore>> nearbyMobs = new ArrayList<>();

    public MobTargetComponent() {}

    public void clearMobs() {
        nearbyMobs.clear();
    }

    public void addMob(@Nonnull Ref<EntityStore> ref) {
        nearbyMobs.add(ref);
    }

    @Nonnull
    public List<Ref<EntityStore>> getNearbyMobs() {
        return Collections.unmodifiableList(nearbyMobs);
    }

    public boolean hasMobs() {
        return !nearbyMobs.isEmpty();
    }

    @Nonnull
    public static ComponentType<EntityStore, MobTargetComponent> getComponentType() {
        return HyStuck.get().getMobTargetComponentType();
    }

    @Override
    public Component<EntityStore> clone() {
        MobTargetComponent cloned = new MobTargetComponent();
        cloned.nearbyMobs.addAll(this.nearbyMobs);
        return cloned;
    }
}
