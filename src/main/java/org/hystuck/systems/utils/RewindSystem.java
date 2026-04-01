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
import com.hypixel.hytale.server.core.entity.effect.ActiveEntityEffect;
import com.hypixel.hytale.server.core.entity.effect.EffectControllerComponent;
import com.hypixel.hytale.server.core.entity.entities.player.movement.MovementManager;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.DeathComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.DeathSystems;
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
import org.hystuck.components.RewindTrackerComponent;
import org.hystuck.util.EntityStatUtil;

import javax.annotation.Nonnull;
import java.util.logging.Level;

/**
 * Plays back {@link RewindStateComponent} each tick: interpolates or snaps the entity along the rewind path,
 * restores movement, stats, and velocity; on completion removes rewind state, clears position history, updates
 * {@link RewindTrackerComponent}, restores flight and VFX, and notifies {@link CloneComponent} playback.
 * <p>
 * Query: {@link RewindStateComponent}, {@link TransformComponent}.
 */
public class RewindSystem extends EntityTickingSystem<EntityStore> {

    /** Creates the system; registered from {@link org.hystuck.HyStuck#setup()}. */
    public RewindSystem() {
    }

    private Query<EntityStore> query;

    /**
     * @return entities that have an active rewind state and a transform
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
     * @return {@code false} (single-threaded)
     */
    @Override
    public boolean isParallel(int archetypeChunkSize, int taskCount) {
        return false;
    }

    /**
     * Advances rewind playback for one entity, or finalizes rewind when the path ends.
     *
     * @param dt    delta time in seconds
     * @param index entity index within the chunk
     * @param chunk archetype chunk
     * @param store entity store
     * @param cb    command buffer for deferred writes
     */
    @Override
    public void tick(float dt, int index,
                     @Nonnull ArchetypeChunk<EntityStore> chunk,
                     @Nonnull Store<EntityStore> store,
                     @Nonnull CommandBuffer<EntityStore> cb) {

        RewindStateComponent rewindState = chunk.getComponent(
                index, RewindStateComponent.getComponentType());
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

            DeathComponent deathComp = store.getComponent(
                    entityRef, DeathComponent.getComponentType());
            if (deathComp != null) {
                cb.removeComponent(entityRef, DeathComponent.getComponentType());
            }

            Ref<EntityStore> trackerOwner = rewindState.getTrackerOwner();
            if (trackerOwner != null && trackerOwner.isValid()) {
                RewindTrackerComponent tracker = store.getComponent(
                        trackerOwner, RewindTrackerComponent.getComponentType());
                if (tracker != null) tracker.decrement();
            }

            restoreFlyingState(entityRef, store, rewindState);
            removeRewindEffect(entityRef, store);

            CloneComponent cloneComp = cb.getComponent(entityRef, CloneComponent.getComponentType());
            if (cloneComp != null) {
                float seconds = rewindState.getTotalDurationSeconds();
                cloneComp.rewind(seconds);
            }

            PositionHistoryComponent history = cb.getComponent(
                    entityRef, PositionHistoryComponent.getComponentType());
            if (history != null) history.clearHistory();

        } else {
            teleportEntity(entityRef, world, state.position(), state.rotation(), cb);
            applyMovementStates(entityRef, store, state.movement());
            applyStats(entityRef, store, state.stats());
        }
    }

    private void teleportEntity(@Nonnull Ref<EntityStore> ref, @Nonnull World world,
                                @Nonnull Vector3d position, @Nonnull Vector3f rotation,
                                @Nonnull CommandBuffer<EntityStore> cb) {
        cb.addComponent(ref, Teleport.getComponentType(),
                Teleport.createForPlayer(world, position, rotation).withoutVelocityReset());
        HeadRotation head = cb.getComponent(ref, HeadRotation.getComponentType());
        if (head != null) head.teleportRotation(rotation);
    }

    private void restoreVelocity(@Nonnull Ref<EntityStore> ref,
                                 @Nonnull Store<EntityStore> store,
                                 @Nonnull PositionHistoryComponent.TimestampedPosition dest) {
        Velocity v = store.getComponent(ref, Velocity.getComponentType());
        if (v != null && dest.velocity() != null) {
            v.set(dest.velocity().getX(), dest.velocity().getY(), dest.velocity().getZ());
        }
    }

    private void applyMovementStates(@Nonnull Ref<EntityStore> ref,
                                     @Nonnull Store<EntityStore> store,
                                     @Nonnull PositionHistoryComponent.MovementSnapshot movement) {
        MovementStatesComponent comp = store.getComponent(
                ref, MovementStatesComponent.getComponentType());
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

    private void applyStats(@Nonnull Ref<EntityStore> ref,
                            @Nonnull Store<EntityStore> store,
                            @Nonnull PositionHistoryComponent.StatsSnapshot stats) {
        EntityStatMap statMap = store.getComponent(
                ref, EntityStatsModule.get().getEntityStatMapComponentType());
        if (statMap != null) {
            EntityStatUtil.applyHealthStaminaDelta(statMap, stats.health(), stats.stamina());
        }
    }

    private void restoreFlyingState(@Nonnull Ref<EntityStore> ref,
                                    @Nonnull Store<EntityStore> store,
                                    @Nonnull RewindStateComponent rewindState) {
        MovementManager movementManager = store.getComponent(
                ref, MovementManager.getComponentType());
        MovementStatesComponent movementStatesComp = store.getComponent(
                ref, MovementStatesComponent.getComponentType());
        PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
        if (movementManager == null || movementStatesComp == null || playerRef == null) return;
        MovementSettings settings = movementManager.getSettings();
        MovementStates states = movementStatesComp.getMovementStates();
        settings.canFly = rewindState.getOriginalCanFly();
        states.flying = rewindState.getOriginalFlying();
        playerRef.getPacketHandler().writeNoCache(new UpdateMovementSettings(settings));
        playerRef.getPacketHandler().writeNoCache(
                new SetMovementStates(new SavedMovementStates(rewindState.getOriginalFlying())));
    }

    private void removeRewindEffect(@Nonnull Ref<EntityStore> ref,
                                    @Nonnull Store<EntityStore> store) {
        EffectControllerComponent ec = store.getComponent(
                ref, EffectControllerComponent.getComponentType());
        if (ec == null) {
            HyStuck.get().getLogger().at(Level.WARNING).log(
                    "[Rewind] removeRewindEffect: No EffectControllerComponent");
            return;
        }
        int effectIndex = EntityEffect.getAssetMap().getIndex("Rewind");
        if (effectIndex >= 0) {
            ec.removeEffect(ref, effectIndex, store);
            boolean stillInvulnerable = ec.getActiveEffects().values().stream()
                    .anyMatch(ActiveEntityEffect::isInvulnerable);
            ec.setInvulnerable(stillInvulnerable);
        } else {
            HyStuck.get().getLogger().at(Level.WARNING).log(
                    "[Rewind] Effect 'Rewind' not found");
        }
    }
}