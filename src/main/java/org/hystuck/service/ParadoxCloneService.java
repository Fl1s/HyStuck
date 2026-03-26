package org.hystuck.service;

import com.hypixel.hytale.component.*;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.*;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSkinComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;
import org.hystuck.components.ParadoxCloneComponent;
import org.hystuck.components.PlayerRecordingComponent;
import com.hypixel.hytale.server.core.modules.entity.component.PersistentModel;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.logging.Level;

public final class ParadoxCloneService {

    private ParadoxCloneService() {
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
        HeadRotation headRot = cb.getComponent(playerRef, HeadRotation.getComponentType());
        if (transform == null || headRot == null) {
            return new SpawnResult.SpawnFailed();
        }

        Vector3d spawnPos = transform.getPosition().clone();
        Vector3f spawnRot = headRot.getRotation().clone();

        long endTick = currentTick + (long) (seconds * 30.0F);
        ParadoxCloneComponent cloneComponent = new ParadoxCloneComponent(frames, endTick);

        ModelComponent playerModel = cb.getComponent(playerRef, ModelComponent.getComponentType());

        Ref<EntityStore> cloneRef = spawnCloneEntity(cb, spawnPos, spawnRot, playerModel, cloneComponent, playerRef);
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
                                                     ModelComponent playerModel,
                                                     ParadoxCloneComponent cloneComponent,
                                                     @Nonnull Ref<EntityStore> playerRef) {

        Holder<EntityStore> holder = EntityStore.REGISTRY.newHolder();

        holder.addComponent(TransformComponent.getComponentType(),
                new TransformComponent(position.clone(), rotation.clone()));

        if (playerModel != null) {
            holder.addComponent(ModelComponent.getComponentType(),
                    new ModelComponent(playerModel.getModel()));
            holder.addComponent(PersistentModel.getComponentType(),
                    new PersistentModel(playerModel.getModel().toReference()));
            if (playerModel.getModel().getBoundingBox() != null) {
                holder.addComponent(BoundingBox.getComponentType(),
                        new BoundingBox(playerModel.getModel().getBoundingBox()));
            }
        }

        PlayerSkinComponent playerSkin = cb.getComponent(playerRef,
                PlayerSkinComponent.getComponentType());
        if (playerSkin != null) {
            holder.addComponent(PlayerSkinComponent.getComponentType(),
                    (PlayerSkinComponent) playerSkin.clone());
        }

        holder.addComponent(HeadRotation.getComponentType(), new HeadRotation(rotation));
        holder.addComponent(MovementStatesComponent.getComponentType(), new MovementStatesComponent());
        holder.addComponent(ParadoxCloneComponent.getComponentType(), cloneComponent);
        holder.ensureComponent(UUIDComponent.getComponentType());
        holder.addComponent(NetworkId.getComponentType(),
                new NetworkId(cb.getExternalData().takeNextNetworkId()));

        return cb.addEntity(holder, AddReason.SPAWN);
    }
}
