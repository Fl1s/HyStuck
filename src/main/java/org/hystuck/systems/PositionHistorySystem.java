package org.hystuck.systems;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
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
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.components.PositionHistoryComponent;
import org.hystuck.components.RewindStateComponent;

import javax.annotation.Nonnull;

public class PositionHistorySystem extends EntityTickingSystem<EntityStore> {
    private Query<EntityStore> query;

    @Nonnull
    public Query<EntityStore> getQuery() {
        if (this.query == null) {
            this.query = Query.and(PositionHistoryComponent.getComponentType(), TransformComponent.getComponentType());
        }

        return this.query;
    }

    public boolean isParallel(int archetypeChunkSize, int taskCount) {
        return false;
    }

    public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> archetypeChunk, @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        RewindStateComponent rewindingState = (RewindStateComponent)archetypeChunk.getComponent(index, RewindStateComponent.getComponentType());
        if (rewindingState == null) {
            PositionHistoryComponent history = (PositionHistoryComponent)archetypeChunk.getComponent(index, PositionHistoryComponent.getComponentType());
            TransformComponent transform = (TransformComponent)archetypeChunk.getComponent(index, TransformComponent.getComponentType());
            HeadRotation headRotation = (HeadRotation)archetypeChunk.getComponent(index, HeadRotation.getComponentType());
            if (history != null && transform != null && headRotation != null) {
                long worldTick = ((EntityStore)store.getExternalData()).getWorld().getTick();
                Vector3d position = transform.getPosition();
                Vector3f rotation = headRotation.getRotation();
                Velocity velocityComp = (Velocity)archetypeChunk.getComponent(index, Velocity.getComponentType());
                Vector3d velocity = velocityComp != null ? velocityComp.getVelocity() : new Vector3d();
                MovementStatesComponent movementStatesComp = (MovementStatesComponent)archetypeChunk.getComponent(index, MovementStatesComponent.getComponentType());
                PositionHistoryComponent.MovementSnapshot movement;
                if (movementStatesComp != null) {
                    MovementStates states = movementStatesComp.getMovementStates();
                    movement = new PositionHistoryComponent.MovementSnapshot(states.onGround, states.inFluid, states.sprinting, states.crouching);
                } else {
                    movement = PositionHistoryComponent.MovementSnapshot.DEFAULT;
                }

                EntityStatMap statMap = (EntityStatMap)archetypeChunk.getComponent(index, EntityStatsModule.get().getEntityStatMapComponentType());
                PositionHistoryComponent.StatsSnapshot stats;
                if (statMap != null) {
                    EntityStatValue healthStat = statMap.get(DefaultEntityStatTypes.getHealth());
                    EntityStatValue staminaStat = statMap.get(DefaultEntityStatTypes.getStamina());
                    stats = new PositionHistoryComponent.StatsSnapshot(healthStat != null ? healthStat.get() : 20.0F, healthStat != null ? healthStat.getMax() : 20.0F, staminaStat != null ? staminaStat.get() : 100.0F, staminaStat != null ? staminaStat.getMax() : 100.0F);
                } else {
                    stats = PositionHistoryComponent.StatsSnapshot.DEFAULT;
                }

                history.maybeSample(worldTick, position, rotation, velocity, movement, stats);
            }
        }
    }
}