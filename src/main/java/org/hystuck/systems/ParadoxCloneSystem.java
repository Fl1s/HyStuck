package org.hystuck.systems;

import com.hypixel.hytale.component.*;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatValue;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatsModule;
import com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;
import org.hystuck.components.ParadoxCloneComponent;
import org.hystuck.components.PlayerRecordingComponent;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.logging.Level;

public class ParadoxCloneSystem extends EntityTickingSystem<EntityStore> {

    private Query<EntityStore> query;

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        if (query == null) {
            query = Query.and(
                    ParadoxCloneComponent.getComponentType(),
                    TransformComponent.getComponentType(),
                    HeadRotation.getComponentType()
            );
        }
        return query;
    }

    @Override
    public boolean isParallel(int archetypeChunkSize, int taskCount) {
        return false;
    }

    @Override
    public void tick(float dt, int index,
                     @Nonnull ArchetypeChunk<EntityStore> chunk,
                     @Nonnull Store<EntityStore> store,
                     @Nonnull CommandBuffer<EntityStore> cb) {

        ParadoxCloneComponent clone = chunk.getComponent(index, ParadoxCloneComponent.getComponentType());
        if (clone == null) return;

        Ref<EntityStore> ref = chunk.getReferenceTo(index);
        World world = store.getExternalData().getWorld();

        if (clone.isFinished()) {
            HyStuck.get().getLogger().at(Level.INFO).log(
                    "[ParadoxClone] Playback complete — despawning clone");
            // TODO: эффект исчезновения (частицы, звук)
            cb.removeEntity(ref, RemoveReason.REMOVE);
            return;
        }

        int sampleInterval = HyStuck.get().getPositionSampleIntervalTicks();
        PlayerRecordingComponent.Frame frame = clone.advance(dt, sampleInterval);
        if (frame == null) return;

        Teleport teleport = Teleport.createForPlayer(world, frame.position(), frame.rotation())
                .withoutVelocityReset();
        cb.addComponent(ref, Teleport.getComponentType(), teleport);

        Velocity velocity = chunk.getComponent(index, Velocity.getComponentType());
        if (velocity != null) {
            velocity.set(0, 0, 0);
        }

        HeadRotation headRotation = chunk.getComponent(index, HeadRotation.getComponentType());
        if (headRotation != null) {
            headRotation.teleportRotation(frame.headRotation());
        }

        MovementStatesComponent movComp = chunk.getComponent(index, MovementStatesComponent.getComponentType());
        if (movComp != null) {
            var states = movComp.getMovementStates();
            states.onGround = frame.onGround();
            states.inFluid = frame.inFluid();
            states.sprinting = frame.isSprinting();
            states.crouching = frame.isCrouching();
            states.idle = frame.isIdle();
            states.falling = frame.isFalling();
            states.jumping = frame.isJumping();
        }

        EntityStatMap statMap = chunk.getComponent(index,
                EntityStatsModule.get().getEntityStatMapComponentType());
        if (statMap != null) {
            EntityStatValue hp = statMap.get(DefaultEntityStatTypes.getHealth());
            if (hp != null) {
                float diff = frame.health() - hp.get();
                if (Math.abs(diff) > 0.01F) statMap.addStatValue(DefaultEntityStatTypes.getHealth(), diff);
            }
            EntityStatValue sp = statMap.get(DefaultEntityStatTypes.getStamina());
            if (sp != null) {
                float diff = frame.stamina() - sp.get();
                if (Math.abs(diff) > 0.01F) statMap.addStatValue(DefaultEntityStatTypes.getStamina(), diff);
            }
        }
        long framePlaybackTick = frame.tickNumber();
        List<PlayerRecordingComponent.ActionEvent> events = clone.pollActions(framePlaybackTick);

        for (PlayerRecordingComponent.ActionEvent event : events) {
            replayAction(ref, event, store, cb);
        }
    }

    private void replayAction(@Nonnull Ref<EntityStore> ref,
                              @Nonnull PlayerRecordingComponent.ActionEvent event,
                              @Nonnull Store<EntityStore> store,
                              @Nonnull CommandBuffer<EntityStore> cb) {
        switch (event) {
            case PlayerRecordingComponent.ActionEvent.MeleeAttack atk -> {
                Vector3d pos = store.getComponent(ref, TransformComponent.getComponentType()).getPosition();
                SoundUtil.playSoundEvent3d(
                        SoundEvent.getAssetMap().getIndex("SFX_MeleeSwing"),
                        SoundCategory.SFX,
                        pos,
                        store
                );
            }
            case PlayerRecordingComponent.ActionEvent.ItemUse use -> {
                HyStuck.get().getLogger().at(Level.FINE).log(
                        "[ParadoxClone] Replaying item use: %s", use.interactionId());
            }
            case PlayerRecordingComponent.ActionEvent.Block block -> {
            }
        }
    }
}