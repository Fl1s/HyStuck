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

public class NearbyPlayerComponent implements Component<EntityStore> {

    private final List<Ref<EntityStore>> nearbyPlayers = new ArrayList<>();

    @Nonnull
    public static ComponentType<EntityStore, NearbyPlayerComponent> getComponentType() {
        return HyStuck.get().getNearbyPlayerComponentType();
    }

    public void clear() {
        nearbyPlayers.clear();
    }

    public void add(@Nonnull Ref<EntityStore> ref) {
        nearbyPlayers.add(ref);
    }

    @Nonnull
    public List<Ref<EntityStore>> getPlayers() {
        return Collections.unmodifiableList(nearbyPlayers);
    }

    @Override
    public Component<EntityStore> clone() {
        NearbyPlayerComponent c = new NearbyPlayerComponent();
        c.nearbyPlayers.addAll(this.nearbyPlayers);
        return c;
    }
}
