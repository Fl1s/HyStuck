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
import org.hystuck.systems.blocks.BlockBreakSystem;
import org.hystuck.systems.blocks.BlockPlaceSystem;
import org.hystuck.systems.blocks.BlockPlaybackSystem;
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

/**
 * Main plugin class for HyStuck: registers ECS component types, combined inventory wiring, tick systems for
 * position history, rewind playback, clone paradox logic, and spatial targeting; exposes component type tokens
 * for other modules; registers the charged rewind interaction.
 */
public class HyStuck extends JavaPlugin {
    private static HyStuck instance;

    private ComponentType<EntityStore, PositionHistoryComponent> positionHistoryComponentType;
    private ComponentType<EntityStore, RewindStateComponent> rewindStateComponentType;
    private ComponentType<EntityStore, NearbyMobComponent> nearbyMobComponentType;
    private ComponentType<EntityStore, NearbyPlayerComponent> nearbyPlayerComponentType;
    private ComponentType<EntityStore, NearbyCloneComponent> nearbyCloneComponentType;
    private ComponentType<EntityStore, PlayerRecordingComponent> playerRecordingComponentType;
    private ComponentType<EntityStore, CloneComponent> cloneComponentType;
    private ComponentType<EntityStore, RewindPendingComponent> rewindPendingComponentType;
    private ComponentType<EntityStore, RewindTrackerComponent> rewindTrackerComponentType;
    private ComponentType<EntityStore, CloneSpawnCounterComponent> cloneSpawnCounterComponentType;
    private ComponentType<EntityStore, CloneLineageComponent> cloneLineageComponentType;
    private ComponentType<EntityStore, KillSubsequentClonesComponent> killSubsequentClonesComponentType;
    private ComponentType<EntityStore, BlockHistoryComponent> blockHistoryComponentType;
    private ComponentType<EntityStore, BlockPlaybackComponent> blockPlaybackComponentType;
    private ComponentType<EntityStore, BlockRewindStateComponent> blockRewindStateComponentType;


    /**
     * @param init server-provided plugin bootstrap data
     */
    public HyStuck(@Nonnull JavaPluginInit init) {
        super(init);
    }

    /**
     * @return the plugin singleton (set during {@link #setup()})
     */
    @Nonnull
    public static HyStuck get() {
        return instance;
    }

    /**
     * Registers all HyStuck component types, inventory combination, entity systems, the {@link PlayerReadyEvent}
     * handler, and the {@code RewindExecute} interaction codec.
     */
    @Override
    protected void setup() {
        instance = this;

        positionHistoryComponentType = EntityStore.REGISTRY.registerComponent(
                PositionHistoryComponent.class,
                () -> new PositionHistoryComponent(GameConstants.positionSampleIntervalTicks, GameConstants.maxHistorySeconds));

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
                () -> new PlayerRecordingComponent(GameConstants.positionSampleIntervalTicks, GameConstants.maxHistorySeconds, 0));

        cloneComponentType = EntityStore.REGISTRY.registerComponent(
                CloneComponent.class,
                () -> {
                    throw new UnsupportedOperationException("Must be created with parameters");
                });
        killSubsequentClonesComponentType = EntityStore.REGISTRY.registerComponent(
                KillSubsequentClonesComponent.class,
                () -> {
                    throw new UnsupportedOperationException("Must be created with parameters");
                });
        blockHistoryComponentType = EntityStore.REGISTRY.registerComponent(
                BlockHistoryComponent.class,
                () -> new BlockHistoryComponent(GameConstants.maxHistorySeconds));

        blockPlaybackComponentType = EntityStore.REGISTRY.registerComponent(
                BlockPlaybackComponent.class,
                () -> {
                    throw new UnsupportedOperationException("Must be created with parameters");
                });

        blockRewindStateComponentType = EntityStore.REGISTRY.registerComponent(
                BlockRewindStateComponent.class,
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
        getEntityStoreRegistry().registerSystem(new KillSubsequentClonesSystem());
        getEntityStoreRegistry().registerSystem(new BlockBreakSystem());
        getEntityStoreRegistry().registerSystem(new BlockPlaceSystem());
        getEntityStoreRegistry().registerSystem(new BlockPlaybackSystem());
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

    /**
     * Ensures per-player components exist when a player finishes loading: nearby entity lists, position recording,
     * rewind tracker, and clone spawn counter.
     *
     * @param event join-ready event for the player
     */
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
                    new PlayerRecordingComponent(GameConstants.positionSampleIntervalTicks, GameConstants.maxHistorySeconds, joinTick));

        if (store.getComponent(ref, rewindTrackerComponentType) == null)
            store.addComponent(ref, rewindTrackerComponentType, new RewindTrackerComponent());

        if (store.getComponent(ref, cloneSpawnCounterComponentType) == null)
            store.addComponent(ref, cloneSpawnCounterComponentType, new CloneSpawnCounterComponent());

        if (store.getComponent(ref, blockHistoryComponentType) == null)
            store.addComponent(ref, blockHistoryComponentType,
                    new BlockHistoryComponent(GameConstants.maxHistorySeconds));
    }

    /**
     * @return registered type for {@link PositionHistoryComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, PositionHistoryComponent> getPositionHistoryComponentType() {
        return positionHistoryComponentType;
    }

    /**
     * @return registered type for {@link BlockHistoryComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, BlockHistoryComponent> getBlockHistoryComponentType() {
        return blockHistoryComponentType;
    }

    @Nonnull
    public ComponentType<EntityStore, BlockRewindStateComponent> getBlockRewindStateComponentType() {
        return blockRewindStateComponentType;
    }

    /**
     * @return registered type for {@link BlockPlaybackComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, BlockPlaybackComponent> getBlockPlaybackComponentType() {
        return blockPlaybackComponentType;
    }


    /**
     * @return registered type for {@link KillSubsequentClonesComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, KillSubsequentClonesComponent> getKillSubsequentClonesComponentType() {
        return killSubsequentClonesComponentType;
    }

    /**
     * @return registered type for {@link CloneLineageComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, CloneLineageComponent> getCloneLineageComponentType() {
        return cloneLineageComponentType;
    }

    /**
     * @return registered type for {@link CloneSpawnCounterComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, CloneSpawnCounterComponent> getCloneSpawnCounterComponentType() {
        return cloneSpawnCounterComponentType;
    }

    /**
     * @return registered type for {@link RewindTrackerComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, RewindTrackerComponent> getRewindTrackerComponentType() {
        return rewindTrackerComponentType;
    }

    /**
     * @return registered type for {@link RewindPendingComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, RewindPendingComponent> getRewindPendingComponentType() {
        return rewindPendingComponentType;
    }

    /**
     * @return registered type for {@link RewindStateComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, RewindStateComponent> getRewindStateComponentType() {
        return rewindStateComponentType;
    }

    /**
     * @return registered type for {@link NearbyMobComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, NearbyMobComponent> getNearbyMobComponentType() {
        return nearbyMobComponentType;
    }

    /**
     * @return registered type for {@link NearbyPlayerComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, NearbyPlayerComponent> getNearbyPlayerComponentType() {
        return nearbyPlayerComponentType;
    }

    /**
     * @return registered type for {@link NearbyCloneComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, NearbyCloneComponent> getNearbyCloneComponentType() {
        return nearbyCloneComponentType;
    }

    /**
     * @return registered type for {@link PlayerRecordingComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, PlayerRecordingComponent> getPlayerRecordingComponentType() {
        return playerRecordingComponentType;
    }

    /**
     * @return registered type for {@link CloneComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, CloneComponent> getCloneComponentType() {
        return cloneComponentType;
    }
}