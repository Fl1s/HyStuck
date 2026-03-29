package org.hystuck.systems.utils;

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
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;
import org.hystuck.components.CloneComponent;
import org.hystuck.components.PositionHistoryComponent;
import org.hystuck.components.RewindStateComponent;
import org.hystuck.service.RewindTracker;
import org.hystuck.util.EntityStatUtil;

import javax.annotation.Nonnull;
import java.util.logging.Level;

/**
 * Drives {@link org.hystuck.components.RewindStateComponent}: teleports/interpolates, then restores velocity,
 * movement, stats, flight flags, and clears history when the rewind completes.
 */
public class RewindSystem extends EntityTickingSystem<EntityStore> {

    /** Creates the system (registered by the plugin). */
    public RewindSystem() {
    }

    private Query<EntityStore> query;

    /**
     * @return entities with active {@link RewindStateComponent} and a transform
     */
    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        if (this.query == null) {
            this.query = Query.and(
                    RewindStateComponent.getComponentType(),
                    TransformComponent.getComponentType()
            );
        }
        return this.query;
    }

    /**
     * @return {@code false} (runs single-threaded)
     */
    @Override
    public boolean isParallel(int archetypeChunkSize, int taskCount) {
        return false;
    }

    /**
     * Interpolates rewind playback each tick; on completion teleports to the destination, restores state,
     * decrements {@link RewindTracker}, and clears history.
     *
     * @param dt    delta seconds
     * @param index entity index in the chunk
     * @param chunk archetype chunk
     * @param store entity store
     * @param cb    command buffer
     */
    @Override
    public void tick(float dt, int index,
                     @Nonnull ArchetypeChunk<EntityStore> chunk,
                     @Nonnull Store<EntityStore> store,
                     @Nonnull CommandBuffer<EntityStore> cb) {

        RewindStateComponent rewindState = chunk.getComponent(index, RewindStateComponent.getComponentType());
        if (rewindState == null) return;

        Ref<EntityStore> entityRef = chunk.getReferenceTo(index);
        World world = store.getExternalData().getWorld();
        RewindStateComponent.InterpolatedState state = rewindState.tick(dt);

        if (state == null) {
            PositionHistoryComponent.TimestampedPosition dest = rewindState.getDestination();

            teleportEntity(entityRef, world, dest.position(), dest.rotation(), cb);
            restoreVelocity(entityRef, store, dest);
            applyMovementStates(entityRef, store, dest.movement());
            applyStats(entityRef, store, dest.stats());

            cb.removeComponent(entityRef, RewindStateComponent.getComponentType());
            RewindTracker.decrement();
            restoreFlyingState(entityRef, store, rewindState);
            removeRewindEffect(entityRef, store);

            CloneComponent cloneComp = cb.getComponent(entityRef,
                    CloneComponent.getComponentType());
            if (cloneComp != null) {
                float seconds = rewindState.getTotalDurationSeconds();
                cloneComp.rewind(seconds);
            }

            PositionHistoryComponent history = cb.getComponent(entityRef, PositionHistoryComponent.getComponentType());
            if (history != null) history.clearHistory();

        } else {
            teleportEntity(entityRef, world, state.position(), state.rotation(), cb);
            applyMovementStates(entityRef, store, state.movement());
            applyStats(entityRef, store, state.stats());
        }
    }

    /**
     * Queues a teleport for the entity and syncs head rotation.
     */
    private void teleportEntity(@Nonnull Ref<EntityStore> ref, @Nonnull World world,
                                @Nonnull Vector3d position, @Nonnull Vector3f rotation,
                                @Nonnull CommandBuffer<EntityStore> cb) {
        cb.addComponent(ref, Teleport.getComponentType(),
                Teleport.createForPlayer(world, position, rotation).withoutVelocityReset());
        HeadRotation head = cb.getComponent(ref, HeadRotation.getComponentType());
        if (head != null) head.teleportRotation(rotation);
    }

    /**
     * Copies velocity from the rewind destination sample onto the {@link Velocity} component.
     */
    private void restoreVelocity(@Nonnull Ref<EntityStore> ref,
                                 @Nonnull Store<EntityStore> store,
                                 @Nonnull PositionHistoryComponent.TimestampedPosition dest) {
        Velocity v = store.getComponent(ref, Velocity.getComponentType());
        if (v != null && dest.velocity() != null) {
            v.set(dest.velocity().getX(), dest.velocity().getY(), dest.velocity().getZ());
        }
    }

    /**
     * Writes movement flags from the history snapshot into {@link MovementStatesComponent}.
     */
    private void applyMovementStates(@Nonnull Ref<EntityStore> ref,
                                     @Nonnull Store<EntityStore> store,
                                     @Nonnull PositionHistoryComponent.MovementSnapshot movement) {
        MovementStatesComponent comp = store.getComponent(ref, MovementStatesComponent.getComponentType());
        if (comp == null) return;
        MovementStates states = comp.getMovementStates();

        states.onGround = movement.onGround();
        states.inFluid = movement.inFluid();
        states.sprinting = movement.isSprinting();
        states.crouching = movement.isCrouching();
        states.idle = movement.isIdle();
        states.falling = movement.isFalling();
        states.jumping = movement.isJumping();
    }

    /**
     * Applies health/stamina toward the interpolated stats snapshot.
     */
    private void applyStats(@Nonnull Ref<EntityStore> ref,
                            @Nonnull Store<EntityStore> store,
                            @Nonnull PositionHistoryComponent.StatsSnapshot stats) {
        EntityStatMap statMap = store.getComponent(ref, EntityStatsModule.get().getEntityStatMapComponentType());
        if (statMap != null){
            EntityStatUtil.applyHealthStaminaDelta(statMap, stats.health(), stats.stamina());
        }
    }

    /**
     * Restores pre-rewind flight capability and flying state for players and notifies the client.
     */
    private void restoreFlyingState(@Nonnull Ref<EntityStore> ref,
                                    @Nonnull Store<EntityStore> store,
                                    @Nonnull RewindStateComponent rewindState) {
        MovementManager movementManager = store.getComponent(ref, MovementManager.getComponentType());
        MovementStatesComponent movementStatesComp = store.getComponent(ref, MovementStatesComponent.getComponentType());
        PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
        if (movementManager == null || movementStatesComp == null || playerRef == null) return;
        MovementSettings settings = movementManager.getSettings();
        MovementStates states = movementStatesComp.getMovementStates();
        settings.canFly = rewindState.getOriginalCanFly();
        states.flying = rewindState.getOriginalFlying();
        playerRef.getPacketHandler().writeNoCache(new UpdateMovementSettings(settings));
        playerRef.getPacketHandler().writeNoCache(new SetMovementStates(new SavedMovementStates(rewindState.getOriginalFlying())));
    }

    /**
     * Removes the Rewind VFX from {@link EffectControllerComponent} when playback ends.
     */
    private void removeRewindEffect(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store) {
        EffectControllerComponent ec = store.getComponent(ref, EffectControllerComponent.getComponentType());
        if (ec == null) {
            HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] removeRewindEffect: No EffectControllerComponent");
            return;
        }
        int effectIndex = EntityEffect.getAssetMap().getIndex("Rewind");
        if (effectIndex >= 0) {
            ec.removeEffect(ref, effectIndex, store);
            boolean stillInvulnerable = ec.getActiveEffects().values().stream().anyMatch(e -> e.isInvulnerable());
            ec.setInvulnerable(stillInvulnerable);
        } else {
            HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] Effect 'Rewind' not found");
        }
    }
}