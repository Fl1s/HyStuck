package org.hystuck;


import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.components.PositionHistoryComponent;
import org.hystuck.components.RewindStateComponent;
import org.hystuck.interactions.RewindExecuteInteraction;
import org.hystuck.systems.PositionHistorySystem;
import org.hystuck.systems.PositionInitSystem;
import org.hystuck.systems.RewindSystem;

import javax.annotation.Nonnull;
import java.util.logging.Level;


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
        this.positionHistoryComponentType = EntityStore.REGISTRY.registerComponent(
                PositionHistoryComponent.class,
                () -> new PositionHistoryComponent(this.positionSampleIntervalTicks, this.maxHistorySeconds)
        );
        this.rewindStateComponentType = EntityStore.REGISTRY.registerComponent(
                RewindStateComponent.class,
                () -> { throw new UnsupportedOperationException("RewindStateComponent must be created with parameters"); }
        );

        this.getEventRegistry().registerGlobal(PlayerReadyEvent.class, this::onPlayerReady);
        this.getEntityStoreRegistry().registerSystem(new PositionInitSystem());
        this.getEntityStoreRegistry().registerSystem(new PositionHistorySystem());
        this.getEntityStoreRegistry().registerSystem(new RewindSystem());

        this.getCodecRegistry(Interaction.CODEC).register(
                "RewindExecute",
                RewindExecuteInteraction.class,
                RewindExecuteInteraction.CODEC
        );

        this.getLogger().at(Level.INFO).log("Rewind setup complete (mob-only mode)");
    }

    private void onPlayerReady(@Nonnull PlayerReadyEvent event) {
        Player player = event.getPlayer();
        Ref<EntityStore> playerRef = player.getReference();
        if (playerRef == null) {
            this.getLogger().at(Level.WARNING).log("[Rewind] playerRef is null!");
        } else {
            Store<EntityStore> store = playerRef.getStore();
            PositionHistoryComponent existing = (PositionHistoryComponent)store.getComponent(playerRef, this.positionHistoryComponentType);
            if (existing == null) {
                store.addComponent(playerRef, this.positionHistoryComponentType, new PositionHistoryComponent(this.positionSampleIntervalTicks, this.maxHistorySeconds));
            }

        }
    }

    @Nonnull
    public ComponentType<EntityStore, PositionHistoryComponent> getPositionHistoryComponentType() {
        return positionHistoryComponentType;
    }

    @Nonnull
    public ComponentType<EntityStore, RewindStateComponent> getRewindStateComponentType() {
        return rewindStateComponentType;
    }

    public int getPositionSampleIntervalTicks() {
        return positionSampleIntervalTicks;
    }

    public int getMaxHistorySeconds() {
        return maxHistorySeconds;
    }
}
