package org.hystuck;


import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.components.PositionHistoryComponent;
import org.hystuck.components.RewindStateComponent;

import javax.annotation.Nonnull;


public class HyStuck extends JavaPlugin {
    public static final boolean DEBUG = false;
    private static HyStuck instance;
    private int positionSampleIntervalTicks = 3;
    private int maxHistorySeconds = 30;
    private ComponentType<EntityStore, PositionHistoryComponent> positionHistoryComponentType;
    private ComponentType<EntityStore, RewindStateComponent> rewindStateComponentType;

    @Nonnull
    public static HyStuck get() {
        return instance;
    }

    public HyStuck(@Nonnull JavaPluginInit init) {
        super(init);
    }

    protected void setup() {
        instance = this;
        this.positionHistoryComponentType = EntityStore.REGISTRY.registerComponent(PositionHistoryComponent.class, () -> new PositionHistoryComponent(this.positionSampleIntervalTicks, this.maxHistorySeconds));
        this.rewindStateComponentType = EntityStore.REGISTRY.registerComponent(RewindStateComponent.class, () -> {
            throw new UnsupportedOperationException("RewindingStateComponent must be created with parameters");
        });
    }

    @Nonnull
    public ComponentType<EntityStore, PositionHistoryComponent> getPositionHistoryComponentType() {
        return positionHistoryComponentType;
    }
    @Nonnull
    public ComponentType<EntityStore, RewindStateComponent> getRewindStateComponentType() {
        return rewindStateComponentType;
    }
}