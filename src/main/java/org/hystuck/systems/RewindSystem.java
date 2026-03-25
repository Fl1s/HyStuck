package org.hystuck.systems;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.protocol.MovementSettings;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.protocol.SavedMovementStates;
import com.hypixel.hytale.protocol.packets.player.SetMovementStates;
import com.hypixel.hytale.protocol.packets.player.UpdateMovementSettings;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.EntityEffect;
import com.hypixel.hytale.server.core.entity.effect.EffectControllerComponent;
import com.hypixel.hytale.server.core.entity.entities.player.movement.MovementManager;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatsModule;
import com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;
import org.hystuck.components.PositionHistoryComponent;
import org.hystuck.components.RewindStateComponent;

import java.util.logging.Level;
import javax.annotation.Nonnull;

public class RewindSystem extends EntityTickingSystem<EntityStore> {
    private Query<EntityStore> query;

    @Nonnull
    public Query<EntityStore> getQuery() {
        if (this.query == null) {
            this.query = Query.and(RewindStateComponent.getComponentType(), TransformComponent.getComponentType());
        }

        return this.query;
    }

    public boolean isParallel(int archetypeChunkSize, int taskCount) {
        return false;
    }

    public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> archetypeChunk, @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        RewindStateComponent rewindState = (RewindStateComponent)archetypeChunk.getComponent(index, RewindStateComponent.getComponentType());
        if (rewindState != null) {
            Ref<EntityStore> entityRef = archetypeChunk.getReferenceTo(index);
            World world = ((EntityStore)store.getExternalData()).getWorld();
            RewindStateComponent.InterpolatedState state = rewindState.tick(dt);
            if (state == null) {
                PositionHistoryComponent.TimestampedPosition destination = rewindState.getDestination();
                this.teleportPlayer(entityRef, world, destination.position(), destination.rotation(), commandBuffer);
                this.restoreSnapshotState(entityRef, store, destination);
                commandBuffer.removeComponent(entityRef, RewindStateComponent.getComponentType());
                this.restoreFlyingState(entityRef, store, rewindState);
                this.removeRewindEffect(entityRef, store);
                PositionHistoryComponent history = (PositionHistoryComponent)commandBuffer.getComponent(entityRef, PositionHistoryComponent.getComponentType());
                if (history != null) {
                    history.clearHistory();
                }

            } else {
                this.teleportPlayer(entityRef, world, state.position(), state.rotation(), commandBuffer);
                this.applyInterpolatedMovement(entityRef, store, state.movement());
                this.applyInterpolatedStats(entityRef, store, state.stats());
            }
        }
    }

    private void teleportPlayer(@Nonnull Ref<EntityStore> entityRef, @Nonnull World world, @Nonnull Vector3d position, @Nonnull Vector3f rotation, @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        Teleport teleport = Teleport.createForPlayer(world, position, rotation).withoutVelocityReset();
        commandBuffer.addComponent(entityRef, Teleport.getComponentType(), teleport);
        HeadRotation headRotation = commandBuffer.getComponent(entityRef, HeadRotation.getComponentType());
        if (headRotation != null) {
            headRotation.teleportRotation(rotation);
        }

    }

    private void restoreFlyingState(@Nonnull Ref<EntityStore> entityRef, @Nonnull Store<EntityStore> store, @Nonnull RewindStateComponent rewindState) {
        MovementManager movementManager = (MovementManager)store.getComponent(entityRef, MovementManager.getComponentType());
        MovementStatesComponent movementStatesComponent = (MovementStatesComponent)store.getComponent(entityRef, MovementStatesComponent.getComponentType());
        PlayerRef playerRef = store.getComponent(entityRef, PlayerRef.getComponentType());
        if (movementManager != null && movementStatesComponent != null && playerRef != null) {
            MovementSettings settings = movementManager.getSettings();
            MovementStates states = movementStatesComponent.getMovementStates();
            settings.canFly = rewindState.getOriginalCanFly();
            states.flying = rewindState.getOriginalFlying();
            playerRef.getPacketHandler().writeNoCache(new UpdateMovementSettings(settings));
            playerRef.getPacketHandler().writeNoCache(new SetMovementStates(new SavedMovementStates(rewindState.getOriginalFlying())));
        }
    }

    private void removeRewindEffect(@Nonnull Ref<EntityStore> entityRef, @Nonnull Store<EntityStore> store) {
        EffectControllerComponent effectController = (EffectControllerComponent)store.getComponent(entityRef, EffectControllerComponent.getComponentType());
        if (effectController == null) {
            HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] removeRewindEffect: No EffectControllerComponent");
        } else {
            int effectIndex = EntityEffect.getAssetMap().getIndex("Rewind");
            HyStuck.get().getLogger().at(Level.INFO).log("[Rewind] removeRewindEffect: effectIndex=%d, isInvulnerable=%b", effectIndex, effectController.isInvulnerable());
            if (effectIndex >= 0) {
                effectController.removeEffect(entityRef, effectIndex, store);
                boolean stillInvulnerable = effectController.getActiveEffects().values().stream().anyMatch((effect) -> effect.isInvulnerable());
                effectController.setInvulnerable(stillInvulnerable);
                HyStuck.get().getLogger().at(Level.INFO).log("[Rewind] Effect removed, isInvulnerable now=%b", effectController.isInvulnerable());
            } else {
                HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] removeRewindEffect: Effect 'Rewind' not found in asset map");
            }

        }
    }

    private void applyInterpolatedMovement(@Nonnull Ref<EntityStore> entityRef, @Nonnull Store<EntityStore> store, @Nonnull PositionHistoryComponent.MovementSnapshot movement) {
        MovementStatesComponent movementStatesComp = store.getComponent(entityRef, MovementStatesComponent.getComponentType());
        if (movementStatesComp != null) {
            MovementStates states = movementStatesComp.getMovementStates();
            states.onGround = movement.onGround();
            states.inFluid = movement.inFluid();
            states.sprinting = movement.isSprinting();
            states.crouching = movement.isCrouching();
        }
    }

    private void applyInterpolatedStats(@Nonnull Ref<EntityStore> entityRef, @Nonnull Store<EntityStore> store, @Nonnull PositionHistoryComponent.StatsSnapshot stats) {
        EntityStatMap statMap = store.getComponent(entityRef, EntityStatsModule.get().getEntityStatMapComponentType());
        if (statMap != null) {
            int healthIndex = DefaultEntityStatTypes.getHealth();
            if (statMap.get(healthIndex) != null) {
                float currentHealth = statMap.get(healthIndex).get();
                float targetHealth = stats.health();
                float diff = targetHealth - currentHealth;
                if (Math.abs(diff) > 0.01F) {
                    statMap.addStatValue(healthIndex, diff);
                }
            }

            int staminaIndex = DefaultEntityStatTypes.getStamina();
            if (statMap.get(staminaIndex) != null) {
                float currentStamina = statMap.get(staminaIndex).get();
                float targetStamina = stats.stamina();
                float diff = targetStamina - currentStamina;
                if (Math.abs(diff) > 0.01F) {
                    statMap.addStatValue(staminaIndex, diff);
                }
            }

        }
    }

    private void restoreSnapshotState(@Nonnull Ref<EntityStore> entityRef, @Nonnull Store<EntityStore> store, @Nonnull PositionHistoryComponent.TimestampedPosition destination) {
        Velocity velocityComp = store.getComponent(entityRef, Velocity.getComponentType());
        if (velocityComp != null && destination.velocity() != null) {
            velocityComp.set(destination.velocity().getX(), destination.velocity().getY(), destination.velocity().getZ());
        }
    }
}
