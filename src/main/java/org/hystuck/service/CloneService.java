package org.hystuck.service;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.server.npc.NPCPlugin;
import com.hypixel.hytale.server.npc.entities.NPCEntity;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.effect.EffectControllerComponent;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.*;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSkinComponent;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatsModule;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.role.Role;
import com.hypixel.hytale.server.npc.systems.NPCDeathSystems;
import org.hystuck.GameConstants;
import org.hystuck.HyStuck;
import org.hystuck.components.*;
import org.hystuck.util.CloneInventoryUtil;
import org.hystuck.util.EntityStatUtil;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.logging.Level;

/**
 * Spawns a paradox clone entity that replays recent {@link org.hystuck.components.PlayerRecordingComponent.Frame}s
 * via {@link org.hystuck.components.CloneComponent}.
 */
public final class CloneService {

    private CloneService() {
    }

    /**
     * Builds a {@link CloneComponent} from the player's recording, spawns a clone entity at the player's
     * pose, and attaches appearance/movement components copied from the player when available.
     *
     * @param playerRef player entity
     * @param cb        command buffer used for reads and {@code addEntity}
     * @param world     world providing the current tick for frame extraction
     * @param seconds   playback window to pull from history
     * @return spawn outcome; {@link SpawnResult.Success} carries the requested duration when accepted
     */
    @Nonnull
    public static SpawnResult spawnClone(@Nonnull Ref<EntityStore> playerRef,
                                         @Nonnull CommandBuffer<EntityStore> cb,
                                         @Nonnull World world,
                                         float seconds) {

        PlayerRecordingComponent recording = cb.getComponent(
                playerRef, PlayerRecordingComponent.getComponentType());

        if (recording == null) {
            HyStuck.get().getLogger().at(Level.WARNING).log("[ParadoxClone] No recording component on player");
            return new SpawnResult.NoHistory();
        }

        if (!recording.hasEnoughHistory(seconds)) {
            float available = recording.getAvailableSeconds();
            return new SpawnResult.InsufficientHistory(available, seconds);
        }

        long currentTick = world.getTick();
        List<PlayerRecordingComponent.Frame> frames = recording.extractPlaybackFrames(seconds, currentTick);
        if (frames.isEmpty()) {
            return new SpawnResult.NoHistory();
        }

        CloneTimelineBufferComponent timeline = cb.getComponent(
                playerRef, CloneTimelineBufferComponent.getComponentType());
        if (timeline != null) {
            long startTick = frames.getFirst().tickNumber();
            long endTick = frames.getLast().tickNumber();
            timeline.record(startTick, endTick, frames,
                    HyStuck.get().getPositionSampleIntervalTicks());
        }

        TransformComponent transform = cb.getComponent(playerRef, TransformComponent.getComponentType());
        HeadRotation headRotation = cb.getComponent(playerRef, HeadRotation.getComponentType());

        if (transform == null || headRotation == null) {
            return new SpawnResult.SpawnFailed();
        }

        Vector3d spawnPos = transform.getPosition().clone();
        Vector3f spawnRot = transform.getRotation().clone();
        Vector3f headRot = headRotation.getRotation().clone();


        long endTick = currentTick + GameConstants.secondsToTicks(seconds);

        int sampleInterval = HyStuck.get().getPositionSampleIntervalTicks();

        CloneComponent cloneComponent =
                new CloneComponent(frames, endTick, sampleInterval);

        ModelComponent playerModel = cb.getComponent(playerRef, ModelComponent.getComponentType());

        PlayerRecordingComponent.Frame firstFrame = frames.getFirst();

        int spawnIndex = nextSpawnIndex(cb, playerRef);;

        if (spawnCloneEntity(cb, spawnPos, spawnRot, headRot, playerModel, cloneComponent,
                playerRef, firstFrame, spawnIndex) == null) {
            HyStuck.get().getLogger().at(Level.WARNING).log("[ParadoxClone] Failed to spawn clone entity");
            return new SpawnResult.SpawnFailed();
        }

        HyStuck.get().getLogger().at(Level.INFO).log(
                "[ParadoxClone] Clone spawned at %.1f,%.1f,%.1f with %d frames (%.1fs)",
                spawnPos.getX(), spawnPos.getY(), spawnPos.getZ(), frames.size(), seconds);

        return new SpawnResult.Success(seconds);
    }

    public static void spawnHistoricalClone(@Nonnull Ref<EntityStore> playerRef,
                                            @Nonnull CommandBuffer<EntityStore> cb,
                                            @Nonnull World world,
                                            @Nonnull List<PlayerRecordingComponent.Frame> frames,
                                            int sampleInterval) {
        if (frames.isEmpty()) return;

        TransformComponent transform = cb.getComponent(
                playerRef, TransformComponent.getComponentType());
        HeadRotation headRotation = cb.getComponent(
                playerRef, HeadRotation.getComponentType());
        if (transform == null || headRotation == null) return;

        long endTick = world.getTick() + GameConstants.secondsToTicks(
                frames.size() / (float) GameConstants.TICKS_PER_SECOND);

        CloneComponent cloneComponent = new CloneComponent(frames, endTick, sampleInterval);
        ModelComponent playerModel = cb.getComponent(playerRef, ModelComponent.getComponentType());
        PlayerRecordingComponent.Frame firstFrame = frames.getFirst();

        int spawnIndex = nextSpawnIndex(cb, playerRef);

        spawnCloneEntity(cb,
                firstFrame.position().clone(),
                firstFrame.rotation().clone(),
                firstFrame.headRotation().clone(),
                playerModel, cloneComponent, playerRef, firstFrame, spawnIndex);
    }

    /**
     * Assembles a holder with transform, model, skin, and clone playback state, then spawns it into the world.
     *
     * @return reference to the new entity, or {@code null} if spawn failed
     */
    private static Ref<EntityStore> spawnCloneEntity(@Nonnull CommandBuffer<EntityStore> cb,
                                                     @Nonnull Vector3d position,
                                                     @Nonnull Vector3f rotation,
                                                     @Nonnull Vector3f headRotation,
                                                     ModelComponent playerModel,
                                                     CloneComponent cloneComponent,
                                                     @Nonnull Ref<EntityStore> playerRef,
                                                     @Nonnull PlayerRecordingComponent.Frame firstFrame,
                                                     int spawnIndex) {

        Holder<EntityStore> holder = EntityStore.REGISTRY.newHolder();


        holder.addComponent(TransformComponent.getComponentType(),
                new TransformComponent(position.clone(), rotation.clone()));
        holder.addComponent(HeadRotation.getComponentType()
                , new HeadRotation(headRotation.clone()));
        holder.addComponent(EffectControllerComponent.getComponentType(),
                new EffectControllerComponent());
        holder.addComponent(MovementStatesComponent.getComponentType(),
                new MovementStatesComponent());
        holder.addComponent(CloneComponent.getComponentType(),
                cloneComponent);
        holder.addComponent(NetworkId.getComponentType(),
                new NetworkId(cb.getExternalData().takeNextNetworkId()));

        CloneInventoryUtil.addInventoryToHolder(holder, firstFrame.inventory());

        holder.ensureComponent(UUIDComponent.getComponentType());


        NPCEntity npc = new NPCEntity();
        npc.setRoleName("Test_Beacon_Player");

        if (NPCEntity.getComponentType() != null) {
            holder.addComponent(NPCEntity.getComponentType(), npc);
        }
        holder.addComponent(CloneLineageComponent.getComponentType(),
                new CloneLineageComponent(playerRef, spawnIndex));

        if (playerModel != null) {
            holder.addComponent(ModelComponent.getComponentType(),
                    new ModelComponent(playerModel.getModel()));
            holder.addComponent(PersistentModel.getComponentType(),
                    new PersistentModel(playerModel.getModel().toReference()));
            if (playerModel.getModel().getBoundingBox() != null) {
                holder.addComponent(BoundingBox.getComponentType(),
                        new BoundingBox(playerModel.getModel().getBoundingBox()));
            }
            holder.addComponent(Velocity.getComponentType(), new Velocity());
        }

        PlayerSkinComponent playerSkin = cb.getComponent(playerRef,
                PlayerSkinComponent.getComponentType());
        if (playerSkin != null) {
            holder.addComponent(PlayerSkinComponent.getComponentType(),
                    (PlayerSkinComponent) playerSkin.clone());
        }

        EntityStatMap playerStatMap = cb.getComponent(playerRef,
                EntityStatsModule.get().getEntityStatMapComponentType());
        if (playerStatMap != null) {
            EntityStatMap cloneStats = playerStatMap.clone();
            EntityStatUtil.setHealthStaminaAbsolute(cloneStats, firstFrame.health(), firstFrame.stamina());
            holder.addComponent(EntityStatsModule.get().getEntityStatMapComponentType(), cloneStats);
        }

        HyStuck.get().getLogger().at(Level.WARNING).log("[ParadoxClone] SpawnCloneEntity works!");
        return cb.addEntity(holder, AddReason.SPAWN);
    }
    private static int nextSpawnIndex(@Nonnull CommandBuffer<EntityStore> cb,
                                      @Nonnull Ref<EntityStore> playerRef) {
        CloneSpawnCounterComponent counter = cb.getComponent(
                playerRef, CloneSpawnCounterComponent.getComponentType());

        if (counter == null) {
            counter = new CloneSpawnCounterComponent();
            cb.addComponent(playerRef,
                    CloneSpawnCounterComponent.getComponentType(),
                    counter);
        }

        return counter.nextAndIncrement();
    }

    /**
     * Outcome of {@link #spawnClone(Ref, CommandBuffer, World, float)}.
     */
    public sealed interface SpawnResult {
        /**
         * Clone entity was created; value is the playback duration in seconds.
         *
         * @param durationSeconds applied clone playback window in seconds
         */
        record Success(float durationSeconds) implements SpawnResult {
        }

        /**
         * No recording or no extractable frames for the requested window.
         */
        record NoHistory() implements SpawnResult {
        }

        /**
         * Recording does not cover the requested seconds.
         *
         * @param available seconds of recording present
         * @param requested seconds requested for playback
         */
        record InsufficientHistory(float available, float requested) implements SpawnResult {
        }

        /**
         * Holder build or required components missing.
         */
        record SpawnFailed() implements SpawnResult {
        }
    }
}
