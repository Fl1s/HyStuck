package org.hystuck;

import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.event.events.ecs.BreakBlockEvent;
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.components.*;
import org.hystuck.interactions.RewindExecuteInteraction;
import org.hystuck.systems.clones.CloneCollectorSystem;
import org.hystuck.systems.clones.CloneSystem;
import org.hystuck.systems.clones.CloneTargetingSystem;
import org.hystuck.systems.mobs.MobCollectorSystem;
import org.hystuck.systems.mobs.MobTargetingSystem;
import org.hystuck.systems.players.PlayerCollectorSystem;
import org.hystuck.systems.players.PlayerRecordingSystem;
import org.hystuck.systems.players.PlayerTargetingSystem;
import org.hystuck.systems.blocks.BlockBreakSystem;
import org.hystuck.systems.blocks.BlockPlaceSystem;
import org.hystuck.systems.utils.PositionHistorySystem;
import org.hystuck.systems.utils.PositionInitSystem;
import org.hystuck.systems.utils.RewindCompletionSystem;
import org.hystuck.systems.utils.RewindSystem;

import javax.annotation.Nonnull;
import java.util.logging.Level;

/**
 * HyStuck plugin: registers ECS components/systems for rewind history, paradox clone playback,
 * and the {@link org.hystuck.interactions.RewindExecuteInteraction} interaction.
 *
 * <p>History length is controlled by {@link #getPositionSampleIntervalTicks()} (samples per tick step)
 * and {@link #getMaxHistorySeconds()} (cap on how far back stored samples can represent).</p>
 */
public class HyStuck extends JavaPlugin {
    private static HyStuck instance;
    private final int positionSampleIntervalTicks = 1;
    private final int maxHistorySeconds = 600;
    private final int joinTick = 0;

    private ComponentType<EntityStore, PositionHistoryComponent> positionHistoryComponentType;
    private ComponentType<EntityStore, RewindStateComponent> rewindStateComponentType;
    private ComponentType<EntityStore, NearbyMobComponent> nearbyMobComponentType;
    private ComponentType<EntityStore, NearbyPlayerComponent> nearbyPlayerComponentType;
    private ComponentType<EntityStore, NearbyCloneComponent> nearbyCloneComponentType;

    private ComponentType<EntityStore, PlayerRecordingComponent> playerRecordingComponentType;
    private ComponentType<EntityStore, CloneComponent> paradoxCloneComponentType;
    private ComponentType<EntityStore, RewindPendingComponent> rewindPendingComponentType;
    private ComponentType<EntityStore, BlockHistoryComponent> blockChangeHistoryComponentType;

    /**
     * Creates the plugin instance; {@link #setup()} runs later to register components and systems.
     *
     * @param init plugin bootstrap context from the server
     */
    public HyStuck(@Nonnull JavaPluginInit init) {
        super(init);
    }

    /**
     * Returns the loaded plugin singleton.
     *
     * @return the singleton plugin instance after {@link #setup()} has run
     */
    @Nonnull
    public static HyStuck get() {
        return instance;
    }

    /**
     * Registers HyStuck {@link com.hypixel.hytale.component.ComponentType component types}, ECS systems,
     * the rewind interaction codec, and the player-ready hook that attaches per-player components.
     */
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

        nearbyMobComponentType = EntityStore.REGISTRY.registerComponent(
                NearbyMobComponent.class, NearbyMobComponent::new);

        nearbyPlayerComponentType = EntityStore.REGISTRY.registerComponent(
                NearbyPlayerComponent.class, NearbyPlayerComponent::new);

        nearbyCloneComponentType = EntityStore.REGISTRY.registerComponent(
                NearbyCloneComponent.class, NearbyCloneComponent::new);

        playerRecordingComponentType = EntityStore.REGISTRY.registerComponent(
                PlayerRecordingComponent.class,
                () -> new PlayerRecordingComponent(positionSampleIntervalTicks, maxHistorySeconds, joinTick));

        paradoxCloneComponentType = EntityStore.REGISTRY.registerComponent(
                CloneComponent.class,
                () -> {
                    throw new UnsupportedOperationException("Must be created with parameters");
                });

        blockChangeHistoryComponentType = EntityStore.REGISTRY.registerComponent(
                BlockHistoryComponent.class,
                () -> new BlockHistoryComponent(maxHistorySeconds));

        getEntityStoreRegistry().registerSystem(new PositionInitSystem());
        getEntityStoreRegistry().registerSystem(new PositionHistorySystem());
        getEntityStoreRegistry().registerSystem(new PlayerRecordingSystem());
        getEntityStoreRegistry().registerSystem(new RewindCompletionSystem());
        getEntityStoreRegistry().registerSystem(new RewindSystem());
        getEntityStoreRegistry().registerSystem(new CloneSystem());

        getEntityStoreRegistry().registerSystem(new BlockBreakSystem());
        getEntityStoreRegistry().registerSystem(new BlockPlaceSystem());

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
     * Ensures nearby and recording components exist for the joining player, using the world's current tick
     * as the recording baseline.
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

        if (store.getComponent(ref, nearbyMobComponentType) == null) {
            store.addComponent(ref, nearbyMobComponentType, new NearbyMobComponent());
        }
        if (store.getComponent(ref, nearbyPlayerComponentType) == null) {
            store.addComponent(ref, nearbyPlayerComponentType, new NearbyPlayerComponent());
        }

        if (store.getComponent(ref, nearbyCloneComponentType) == null) {
            store.addComponent(ref, nearbyCloneComponentType, new NearbyCloneComponent());
        }

        if (store.getComponent(ref, playerRecordingComponentType) == null) {
            store.addComponent(ref, playerRecordingComponentType,
                    new PlayerRecordingComponent(positionSampleIntervalTicks, maxHistorySeconds, joinTick));
        }

        if (store.getComponent(ref, blockChangeHistoryComponentType) == null) {
            store.addComponent(ref, blockChangeHistoryComponentType,
                    new BlockHistoryComponent(maxHistorySeconds));
        }
    }

    /**
     * Registered ECS type for position history on entities.
     *
     * @return registered type for {@link PositionHistoryComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, PositionHistoryComponent> getPositionHistoryComponentType() {
        return positionHistoryComponentType;
    }

    /**
     * Registered ECS type for queued paradox clone spawn.
     *
     * @return registered type for {@link RewindPendingComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, RewindPendingComponent> getRewindPendingComponentType() {
        return rewindPendingComponentType;
    }

    /**
     * Registered ECS type for active rewind playback state.
     *
     * @return registered type for {@link RewindStateComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, RewindStateComponent> getRewindStateComponentType() {
        return rewindStateComponentType;
    }

    /**
     * Registered ECS type for per-player nearby mob lists.
     *
     * @return registered type for {@link NearbyMobComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, NearbyMobComponent> getNearbyMobComponentType() {
        return nearbyMobComponentType;
    }

    /**
     * Registered ECS type for per-player nearby player lists.
     *
     * @return registered type for {@link NearbyPlayerComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, NearbyPlayerComponent> getNearbyPlayerComponentType() {
        return nearbyPlayerComponentType;
    }

    /**
     * Registered ECS type for per-player nearby clone lists.
     *
     * @return registered type for {@link NearbyCloneComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, NearbyCloneComponent> getNearbyCloneComponentType() {
        return nearbyCloneComponentType;
    }

    /**
     * Registered ECS type for paradox-clone recording buffers.
     *
     * @return registered type for {@link PlayerRecordingComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, PlayerRecordingComponent> getPlayerRecordingComponentType() {
        return playerRecordingComponentType;
    }

    /**
     * Registered ECS type for paradox clone playback.
     *
     * @return registered type for {@link CloneComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, CloneComponent> getParadoxCloneComponentType() {
        return paradoxCloneComponentType;
    }

    /**
     * Registered ECS type for per-player block edit history used during rewind.
     *
     * @return registered type for {@link BlockHistoryComponent}
     */
    @Nonnull
    public ComponentType<EntityStore, BlockHistoryComponent> getBlockChangeHistoryComponentType() {
        return blockChangeHistoryComponentType;
    }

    /**
     * Minimum ticks between {@link PositionHistoryComponent} samples (1 = every tick).
     *
     * @return sample interval in ticks
     */
    public int getPositionSampleIntervalTicks() {
        return positionSampleIntervalTicks;
    }

    /**
     * Upper bound on how many seconds of pose history can be retained (drives ring buffer size).
     *
     * @return max history span in seconds
     */
    public int getMaxHistorySeconds() {
        return maxHistorySeconds;
    }
}