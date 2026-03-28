package org.hystuck.service;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.effect.EffectControllerComponent;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.*;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSkinComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;
import org.hystuck.components.ParadoxCloneComponent;
import org.hystuck.components.PlayerRecordingComponent;
import org.hystuck.components.PositionHistoryComponent;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.logging.Level;

public final class ParadoxCloneService {

    private ParadoxCloneService() {
    }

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

        TransformComponent transform = cb.getComponent(playerRef, TransformComponent.getComponentType());
        HeadRotation headRotation = cb.getComponent(playerRef, HeadRotation.getComponentType());

        if (transform == null || headRotation == null) {
            return new SpawnResult.SpawnFailed();
        }

        Vector3d spawnPos = transform.getPosition().clone();
        Vector3f spawnRot = transform.getRotation().clone();
        Vector3f headRot = headRotation.getRotation().clone();


        long endTick = currentTick + (long) (seconds * 30.0F);

        long fromTick = frames.getLast().tickNumber();
        long toTick = frames.getFirst().tickNumber();
        int sampleInterval = HyStuck.get().getPositionSampleIntervalTicks();

        ParadoxCloneComponent cloneComponent =
                new ParadoxCloneComponent(frames, endTick, sampleInterval);

        ModelComponent playerModel = cb.getComponent(playerRef, ModelComponent.getComponentType());

        Ref<EntityStore> cloneRef = spawnCloneEntity(cb, spawnPos, spawnRot, headRot, playerModel, cloneComponent, playerRef);
        if (cloneRef == null) {
            HyStuck.get().getLogger().at(Level.WARNING).log("[ParadoxClone] Failed to spawn clone entity");
            return new SpawnResult.SpawnFailed();
        }

        HyStuck.get().getLogger().at(Level.INFO).log(
                "[ParadoxClone] Clone spawned at %.1f,%.1f,%.1f with %d frames (%.1fs)",
                spawnPos.getX(), spawnPos.getY(), spawnPos.getZ(), frames.size(), seconds);

        return new SpawnResult.Success(seconds);
    }

    private static Ref<EntityStore> spawnCloneEntity(@Nonnull CommandBuffer<EntityStore> cb,
                                                     @Nonnull Vector3d position,
                                                     @Nonnull Vector3f rotation,
                                                     @Nonnull Vector3f headRotation,
                                                     ModelComponent playerModel,
                                                     ParadoxCloneComponent cloneComponent,
                                                     @Nonnull Ref<EntityStore> playerRef) {

        Holder<EntityStore> holder = EntityStore.REGISTRY.newHolder();


        holder.addComponent(TransformComponent.getComponentType(),
                new TransformComponent(position.clone(), rotation.clone()));
        holder.addComponent(HeadRotation.getComponentType()
                , new HeadRotation(headRotation.clone()));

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

        holder.addComponent(EffectControllerComponent.getComponentType(),
                new EffectControllerComponent());
        holder.addComponent(MovementStatesComponent.getComponentType(),
                new MovementStatesComponent());
        holder.addComponent(ParadoxCloneComponent.getComponentType(),
                cloneComponent);
        holder.addComponent(NetworkId.getComponentType(),
                new NetworkId(cb.getExternalData().takeNextNetworkId()));

        holder.ensureComponent(UUIDComponent.getComponentType());
        return cb.addEntity(holder, AddReason.SPAWN);
    }

    public sealed interface SpawnResult {
        record Success(float durationSeconds) implements SpawnResult {
        }

        record NoHistory() implements SpawnResult {
        }

        record InsufficientHistory(float available, float requested) implements SpawnResult {
        }

        record SpawnFailed() implements SpawnResult {
        }
    }
}
