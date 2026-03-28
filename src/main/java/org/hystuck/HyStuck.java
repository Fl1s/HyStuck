package org.hystuck;

import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Vector3i;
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
import org.hystuck.systems.*;

import javax.annotation.Nonnull;
import java.util.logging.Level;

public class HyStuck extends JavaPlugin {
    public static final boolean DEBUG = false;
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
    private ComponentType<EntityStore, ParadoxCloneComponent> paradoxCloneComponentType;
    private ComponentType<EntityStore, RewindPendingComponent> rewindPendingComponentType;
    private ComponentType<EntityStore, BlockHistoryComponent> blockHistoryComponentType;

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
                ParadoxCloneComponent.class,
                () -> {
                    throw new UnsupportedOperationException("Must be created with parameters");
                });
        blockHistoryComponentType = EntityStore.REGISTRY.registerComponent(
                BlockHistoryComponent.class,
                () -> new BlockHistoryComponent(maxHistorySeconds * 30));


        getEntityStoreRegistry().registerSystem(new PositionInitSystem());
        getEntityStoreRegistry().registerSystem(new PositionHistorySystem());
        getEntityStoreRegistry().registerSystem(new MobCollectorSystem());
        getEntityStoreRegistry().registerSystem(new MobTargetingSystem());
        getEntityStoreRegistry().registerSystem(new PlayerCollectorSystem());
        getEntityStoreRegistry().registerSystem(new PlayerTargetingSystem());
        getEntityStoreRegistry().registerSystem(new CloneCollectorSystem());
        getEntityStoreRegistry().registerSystem(new CloneTargetingSystem());
        getEntityStoreRegistry().registerSystem(new RewindCompletionSystem());
        getEntityStoreRegistry().registerSystem(new RewindSystem());

        getEntityStoreRegistry().registerSystem(new PlayerRecordingSystem());
        getEntityStoreRegistry().registerSystem(new CloneSystem());

        getEventRegistry().registerGlobal(PlayerReadyEvent.class, this::onPlayerReady);
        getEventRegistry().registerGlobal(PlaceBlockEvent.class, this::onBlockPlace);
        getEventRegistry().registerGlobal(BreakBlockEvent.class, this::onBlockBreak);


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

        if (store.getComponent(ref, blockHistoryComponentType) == null)
            store.addComponent(ref, blockHistoryComponentType,
                    new BlockHistoryComponent(maxHistorySeconds * 30));
    }

    private void onBlockPlace(@Nonnull PlaceBlockEvent event) {
        if (event.getItemInHand() == null) return;
        String key = event.getItemInHand().getItem().getId();
        Vector3i pos = event.getTargetBlock();
//        long tick = /* нужен тик — проблема */;
//        globalBlockHistory.record(pos.getX(), pos.getY(), pos.getZ(), "Air", key, tick);
    }
    private void onBlockBreak(@Nonnull BreakBlockEvent event) {
        if (event.getItemInHand() == null) return;
        String key = event.getItemInHand().getItem().getId();
        Vector3i pos = event.getTargetBlock();
//        long tick = /* нужен тик — проблема */;
//        globalBlockHistory.record(pos.getX(), pos.getY(), pos.getZ(), "Air", key, tick);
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
    public ComponentType<EntityStore, BlockHistoryComponent> getBlockHistoryComponentType() {
        return blockHistoryComponentType;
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