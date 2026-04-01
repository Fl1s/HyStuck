package org.hystuck;

import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.components.*;
import org.hystuck.interactions.RewindExecuteInteraction;
import org.hystuck.systems.clones.*;
import org.hystuck.systems.mobs.MobCollectorSystem;
import org.hystuck.systems.mobs.MobTargetingSystem;
import org.hystuck.systems.players.PlayerCollectorSystem;
import org.hystuck.systems.players.PlayerRecordingSystem;
import org.hystuck.systems.players.PlayerTargetingSystem;
import org.hystuck.systems.utils.PositionHistorySystem;
import org.hystuck.systems.utils.PositionInitSystem;
import org.hystuck.systems.utils.RewindCompletionSystem;
import org.hystuck.systems.utils.RewindSystem;

import javax.annotation.Nonnull;
import java.util.logging.Level;

public class HyStuck extends JavaPlugin {
    private static HyStuck instance;
    private final int positionSampleIntervalTicks = 1;
    private final int maxHistorySeconds = 600;

    private ComponentType<EntityStore, PositionHistoryComponent> positionHistoryComponentType;
    private ComponentType<EntityStore, RewindStateComponent> rewindStateComponentType;
    private ComponentType<EntityStore, NearbyMobComponent> nearbyMobComponentType;
    private ComponentType<EntityStore, NearbyPlayerComponent> nearbyPlayerComponentType;
    private ComponentType<EntityStore, NearbyCloneComponent> nearbyCloneComponentType;
    private ComponentType<EntityStore, PlayerRecordingComponent> playerRecordingComponentType;
    private ComponentType<EntityStore, CloneComponent> paradoxCloneComponentType;
    private ComponentType<EntityStore, RewindPendingComponent> rewindPendingComponentType;
    private ComponentType<EntityStore, RewindTrackerComponent> rewindTrackerComponentType;
    private ComponentType<EntityStore, CloneSpawnCounterComponent> cloneSpawnCounterComponentType;
    private ComponentType<EntityStore, CloneTimelineBufferComponent> cloneTimelineBufferComponentType;
    private ComponentType<EntityStore, CloneLineageComponent> cloneLineageComponentType;


    public HyStuck(@Nonnull JavaPluginInit init) {
        super(init);
    }

    @Nonnull
    public static HyStuck get() {
        return instance;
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

        cloneSpawnCounterComponentType = EntityStore.REGISTRY.registerComponent(
                CloneSpawnCounterComponent.class, CloneSpawnCounterComponent::new
        );
        cloneTimelineBufferComponentType = EntityStore.REGISTRY.registerComponent(
                CloneTimelineBufferComponent.class, CloneTimelineBufferComponent::new
        );
        cloneLineageComponentType = EntityStore.REGISTRY.registerComponent(
                CloneLineageComponent.class,
                () -> {
                    throw new UnsupportedOperationException("Must be created with parameters");
                });

        nearbyMobComponentType = EntityStore.REGISTRY.registerComponent(
                NearbyMobComponent.class, NearbyMobComponent::new);

        nearbyPlayerComponentType = EntityStore.REGISTRY.registerComponent(
                NearbyPlayerComponent.class, NearbyPlayerComponent::new);

        nearbyCloneComponentType = EntityStore.REGISTRY.registerComponent(
                NearbyCloneComponent.class, NearbyCloneComponent::new);

        rewindTrackerComponentType = EntityStore.REGISTRY.registerComponent(
                RewindTrackerComponent.class, RewindTrackerComponent::new);

        playerRecordingComponentType = EntityStore.REGISTRY.registerComponent(
                PlayerRecordingComponent.class,
                () -> new PlayerRecordingComponent(positionSampleIntervalTicks, maxHistorySeconds, 0));

        paradoxCloneComponentType = EntityStore.REGISTRY.registerComponent(
                CloneComponent.class,
                () -> {
                    throw new UnsupportedOperationException("Must be created with parameters");
                });

        InventoryComponent.setupCombined(
                InventoryComponent.Storage.getComponentType(),
                InventoryComponent.Armor.getComponentType(),
                InventoryComponent.Hotbar.getComponentType(),
                InventoryComponent.Utility.getComponentType(),
                InventoryComponent.Backpack.getComponentType(),
                InventoryComponent.Tool.getComponentType()
        );

        getEntityStoreRegistry().registerSystem(new PositionInitSystem());
        getEntityStoreRegistry().registerSystem(new PositionHistorySystem());
        getEntityStoreRegistry().registerSystem(new PlayerRecordingSystem());
        getEntityStoreRegistry().registerSystem(new RewindCompletionSystem());
        getEntityStoreRegistry().registerSystem(new RewindSystem());
        getEntityStoreRegistry().registerSystem(new CloneSystem());
        getEntityStoreRegistry().registerSystem(new CloneDeathSystem());
        getEntityStoreRegistry().registerSystem(new MobCollectorSystem());
        getEntityStoreRegistry().registerSystem(new MobTargetingSystem());
        getEntityStoreRegistry().registerSystem(new PlayerCollectorSystem());
        getEntityStoreRegistry().registerSystem(new PlayerTargetingSystem());
        getEntityStoreRegistry().registerSystem(new CloneCollectorSystem());
        getEntityStoreRegistry().registerSystem(new CloneTargetingSystem());

        getEventRegistry().registerGlobal(PlayerReadyEvent.class, this::onPlayerReady);

        getCodecRegistry(Interaction.CODEC).register(
                "RewindExecute", RewindExecuteInteraction.class, RewindExecuteInteraction.CODEC);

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
        long joinTick = store.getExternalData().getWorld().getTick();

        if (store.getComponent(ref, nearbyMobComponentType) == null)
            store.addComponent(ref, nearbyMobComponentType, new NearbyMobComponent());

        if (store.getComponent(ref, nearbyPlayerComponentType) == null)
            store.addComponent(ref, nearbyPlayerComponentType, new NearbyPlayerComponent());

        if (store.getComponent(ref, nearbyCloneComponentType) == null)
            store.addComponent(ref, nearbyCloneComponentType, new NearbyCloneComponent());

        if (store.getComponent(ref, playerRecordingComponentType) == null)
            store.addComponent(ref, playerRecordingComponentType,
                    new PlayerRecordingComponent(positionSampleIntervalTicks, maxHistorySeconds, joinTick));

        if (store.getComponent(ref, rewindTrackerComponentType) == null)
            store.addComponent(ref, rewindTrackerComponentType, new RewindTrackerComponent());

        if (store.getComponent(ref, cloneSpawnCounterComponentType) == null)
            store.addComponent(ref, cloneSpawnCounterComponentType, new CloneSpawnCounterComponent());
    }

    @Nonnull
    public ComponentType<EntityStore, PositionHistoryComponent> getPositionHistoryComponentType() {
        return positionHistoryComponentType;
    }
    @Nonnull
    public ComponentType<EntityStore, CloneLineageComponent> getCloneLineageComponentType() {
        return cloneLineageComponentType;
    }
    @Nonnull
    public ComponentType<EntityStore, CloneTimelineBufferComponent> getCloneTimelineBufferComponentType() {
        return cloneTimelineBufferComponentType;
    }
    @Nonnull
    public ComponentType<EntityStore, CloneSpawnCounterComponent> getCloneSpawnCounterComponentType() {
        return cloneSpawnCounterComponentType;
    }

    @Nonnull
    public ComponentType<EntityStore, RewindTrackerComponent> getRewindTrackerComponentType() {
        return rewindTrackerComponentType;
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
    public ComponentType<EntityStore, NearbyMobComponent> getNearbyMobComponentType() {
        return nearbyMobComponentType;
    }

    @Nonnull
    public ComponentType<EntityStore, NearbyPlayerComponent> getNearbyPlayerComponentType() {
        return nearbyPlayerComponentType;
    }

    @Nonnull
    public ComponentType<EntityStore, NearbyCloneComponent> getNearbyCloneComponentType() {
        return nearbyCloneComponentType;
    }

    @Nonnull
    public ComponentType<EntityStore, PlayerRecordingComponent> getPlayerRecordingComponentType() {
        return playerRecordingComponentType;
    }

    @Nonnull
    public ComponentType<EntityStore, CloneComponent> getParadoxCloneComponentType() {
        return paradoxCloneComponentType;
    }

    public int getPositionSampleIntervalTicks() {
        return positionSampleIntervalTicks;
    }

    public int getMaxHistorySeconds() {
        return maxHistorySeconds;
    }
}