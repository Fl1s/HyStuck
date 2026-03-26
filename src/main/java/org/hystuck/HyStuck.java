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
import org.hystuck.components.*;
//import org.hystuck.interactions.ParadoxExecuteInteraction;
import org.hystuck.interactions.RewindExecuteInteraction;
import org.hystuck.systems.*;

import javax.annotation.Nonnull;
import java.util.logging.Level;

public class HyStuck extends JavaPlugin {
    public static final boolean DEBUG = false;
    private static HyStuck instance;

    private final int positionSampleIntervalTicks = 2;
    private final int maxHistorySeconds = 10;

    private ComponentType<EntityStore, PositionHistoryComponent> positionHistoryComponentType;
    private ComponentType<EntityStore, RewindStateComponent> rewindStateComponentType;
    private ComponentType<EntityStore, MobTargetComponent> mobTargetComponentType;

    private ComponentType<EntityStore, PlayerRecordingComponent> playerRecordingComponentType;
    private ComponentType<EntityStore, ParadoxCloneComponent> paradoxCloneComponentType;
    private ComponentType<EntityStore, RewindPendingComponent> rewindPendingComponentType;

    @Nonnull
    public static HyStuck get() {
        return instance;
    }

    public HyStuck(@Nonnull JavaPluginInit init) {
        super(init);
    }

    @Override
    protected void setup() {
        instance = this;

        positionHistoryComponentType = EntityStore.REGISTRY.registerComponent(
                PositionHistoryComponent.class,
                () -> new PositionHistoryComponent(positionSampleIntervalTicks, maxHistorySeconds));

        rewindStateComponentType = EntityStore.REGISTRY.registerComponent(
                RewindStateComponent.class,
                () -> {
                    throw new UnsupportedOperationException("Must be created with parameters");
                });
        rewindPendingComponentType = EntityStore.REGISTRY.registerComponent(
                RewindPendingComponent.class,
                () -> {
                    throw new UnsupportedOperationException("Must be created with parameters");
                });

        mobTargetComponentType = EntityStore.REGISTRY.registerComponent(
                MobTargetComponent.class, MobTargetComponent::new);

        playerRecordingComponentType = EntityStore.REGISTRY.registerComponent(
                PlayerRecordingComponent.class,
                () -> new PlayerRecordingComponent(positionSampleIntervalTicks, maxHistorySeconds));

        paradoxCloneComponentType = EntityStore.REGISTRY.registerComponent(
                ParadoxCloneComponent.class,
                () -> {
                    throw new UnsupportedOperationException("Must be created with parameters");
                });

        getEntityStoreRegistry().registerSystem(new PositionInitSystem());
        getEntityStoreRegistry().registerSystem(new PositionHistorySystem());
        getEntityStoreRegistry().registerSystem(new MobCollectorSystem());
        getEntityStoreRegistry().registerSystem(new MobTargetingSystem());
        getEntityStoreRegistry().registerSystem(new RewindCompletionSystem());
        getEntityStoreRegistry().registerSystem(new RewindSystem());

        getEntityStoreRegistry().registerSystem(new PlayerRecordingSystem());
        getEntityStoreRegistry().registerSystem(new ParadoxCloneSystem());

        getEventRegistry().registerGlobal(PlayerReadyEvent.class, this::onPlayerReady);

        getCodecRegistry(Interaction.CODEC).register(
                "RewindExecute", RewindExecuteInteraction.class, RewindExecuteInteraction.CODEC);
//        getCodecRegistry(Interaction.CODEC).register(
//                "ParadoxExecute", ParadoxExecuteInteraction.class, ParadoxExecuteInteraction.CODEC);

        getLogger().at(Level.INFO).log("HyStuck setup complete");
    }

    private void onPlayerReady(@Nonnull PlayerReadyEvent event) {
        Player player = event.getPlayer();
        Ref<EntityStore> ref = player.getReference();
        if (ref == null) {
            getLogger().at(Level.WARNING).log("[HyStuck] playerRef is null in onPlayerReady!");
            return;
        }
        Store<EntityStore> store = ref.getStore();

        if (store.getComponent(ref, mobTargetComponentType) == null) {
            store.addComponent(ref, mobTargetComponentType, new MobTargetComponent());
        }

        if (store.getComponent(ref, playerRecordingComponentType) == null) {
            store.addComponent(ref, playerRecordingComponentType,
                    new PlayerRecordingComponent(positionSampleIntervalTicks, maxHistorySeconds));
        }
    }

    @Nonnull
    public ComponentType<EntityStore, PositionHistoryComponent> getPositionHistoryComponentType() {
        return positionHistoryComponentType;
    }

    @Nonnull
    public ComponentType<EntityStore, RewindPendingComponent> getRewindPendingComponentType() {
        return rewindPendingComponentType;
    }

    @Nonnull
    public ComponentType<EntityStore, RewindStateComponent> getRewindStateComponentType() {
        return rewindStateComponentType;
    }

    @Nonnull
    public ComponentType<EntityStore, MobTargetComponent> getMobTargetComponentType() {
        return mobTargetComponentType;
    }

    @Nonnull
    public ComponentType<EntityStore, PlayerRecordingComponent> getPlayerRecordingComponentType() {
        return playerRecordingComponentType;
    }

    @Nonnull
    public ComponentType<EntityStore, ParadoxCloneComponent> getParadoxCloneComponentType() {
        return paradoxCloneComponentType;
    }

    public int getPositionSampleIntervalTicks() {
        return positionSampleIntervalTicks;
    }

    public int getMaxHistorySeconds() {
        return maxHistorySeconds;
    }
}