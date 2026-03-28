package org.hystuck.systems;

import com.hypixel.hytale.component.*;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.EntityEffect;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.OverlapBehavior;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.entity.effect.EffectControllerComponent;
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
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;
import org.hystuck.components.ParadoxCloneComponent;
import org.hystuck.components.PlayerRecordingComponent;
import org.hystuck.components.RewindStateComponent;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.logging.Level;

public class CloneSystem extends EntityTickingSystem<EntityStore> {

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
        if (chunk.getComponent(index, RewindStateComponent.getComponentType()) != null) return;
        if (clone == null) return;

        Ref<EntityStore> ref = chunk.getReferenceTo(index);

        if (clone.isFinished()) {
            HyStuck.get().getLogger().at(Level.INFO).log(
                    "[ParadoxClone] Complete // Despawning clone");
            despawnClone(ref, store, cb);
            return;
        }

        PlayerRecordingComponent.Frame frame = clone.advance(dt);
        if (frame == null) return;

        Teleport teleport = Teleport.createExact(frame.position(), frame.rotation(), frame.headRotation())
                .withoutVelocityReset();
        cb.addComponent(ref, Teleport.getComponentType(), teleport);

        Velocity velocity = chunk.getComponent(index, Velocity.getComponentType());
        if (velocity != null) {
            velocity.set(0, 0, 0);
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
    }
    private void despawnClone(@Nonnull Ref<EntityStore> ref,
                              @Nonnull Store<EntityStore> store,
                              @Nonnull CommandBuffer<EntityStore> cb) {
        TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
        if (transform != null) {
            int sfxIndex = SoundEvent.getAssetMap().getIndex("SFX_Arrow_Fire_Hit");
            if (sfxIndex >= 0) {
                SoundUtil.playSoundEvent3d(sfxIndex, SoundCategory.SFX,
                        transform.getPosition(), store);
            }
        }

        EffectControllerComponent ec = store.getComponent(ref,
                EffectControllerComponent.getComponentType());
        if (ec != null) {
            int effectIndex = EntityEffect.getAssetMap().getIndex("CloneDissipate");
            HyStuck.get().getLogger().at(Level.INFO).log(
                    "[Clone] EffectController=%s, effectIndex=%d",
                    ec != null ? "found" : "NULL",
                    effectIndex);
            EntityEffect effect = EntityEffect.getAssetMap().getAsset(effectIndex);
            if (effect != null && effectIndex >= 0) {
                ec.addEffect(ref, effectIndex, effect, 0.6F,
                        OverlapBehavior.OVERWRITE, store);
            }
        }

        cb.removeEntity(ref, RemoveReason.REMOVE);
    }
}