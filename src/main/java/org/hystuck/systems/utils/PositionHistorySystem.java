package org.hystuck.systems.utils;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatValue;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatsModule;
import com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.components.PositionHistoryComponent;
import org.hystuck.components.RewindStateComponent;

import javax.annotation.Nonnull;

/**
 * Samples {@link PositionHistoryComponent} each tick for entities without an active rewind.
 */
public class PositionHistorySystem extends EntityTickingSystem<EntityStore> {

    private Query<EntityStore> query;

    /**
     * Creates the system; registered from {@link org.hystuck.HyStuck#setup()}.
     */
    public PositionHistorySystem() {
    }

    /**
     * @return entities with position history and transform (movement sampling targets)
     */
    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        if (this.query == null) {
            this.query = Query.and(
                    PositionHistoryComponent.getComponentType(),
                    TransformComponent.getComponentType(),
                    HeadRotation.getComponentType()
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
     * Samples pose, velocity, movement flags, and stats into {@link PositionHistoryComponent} when not rewinding.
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

        if (chunk.getComponent(index, RewindStateComponent.getComponentType()) != null) return;

        PositionHistoryComponent history = chunk.getComponent(index, PositionHistoryComponent.getComponentType());
        TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
        HeadRotation headRotation = chunk.getComponent(index, HeadRotation.getComponentType());
        if (history == null || transform == null || headRotation == null) return;

        long worldTick = store.getExternalData().getWorld().getTick();
        Vector3d position = transform.getPosition();
        Vector3f rotation = headRotation.getRotation();

        Velocity velocityComp = chunk.getComponent(index, Velocity.getComponentType());
        Vector3d velocity = velocityComp != null ? velocityComp.getVelocity() : new Vector3d();

        MovementStatesComponent movementStatesComp = chunk.getComponent(index, MovementStatesComponent.getComponentType());
        PositionHistoryComponent.MovementSnapshot movement;
        if (movementStatesComp != null) {
            MovementStates states = movementStatesComp.getMovementStates();
            movement = new PositionHistoryComponent.MovementSnapshot(
                    states.onGround,
                    states.inFluid,
                    states.sprinting,
                    states.crouching,
                    states.idle,
                    states.falling,
                    states.jumping
            );
        } else {
            movement = PositionHistoryComponent.MovementSnapshot.DEFAULT;
        }

        EntityStatMap statMap = chunk.getComponent(index, EntityStatsModule.get().getEntityStatMapComponentType());
        PositionHistoryComponent.StatsSnapshot stats;
        if (statMap != null) {
            EntityStatValue healthStat = statMap.get(DefaultEntityStatTypes.getHealth());
            EntityStatValue staminaStat = statMap.get(DefaultEntityStatTypes.getStamina());
            stats = new PositionHistoryComponent.StatsSnapshot(
                    healthStat != null ? healthStat.get() : 20.0F,
                    healthStat != null ? healthStat.getMax() : 20.0F,
                    staminaStat != null ? staminaStat.get() : 100.0F,
                    staminaStat != null ? staminaStat.getMax() : 100.0F);
        } else {
            stats = PositionHistoryComponent.StatsSnapshot.DEFAULT;
        }

        history.maybeSample(worldTick, position, rotation, velocity, movement, stats);
    }
}