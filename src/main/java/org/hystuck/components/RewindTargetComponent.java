package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nullable;

public class RewindTargetComponent implements Component<EntityStore> {
    @Nullable
    @Override
    public Component<EntityStore> clone() {
        return null;
    }
}
