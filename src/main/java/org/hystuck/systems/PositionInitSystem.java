package org.hystuck.systems;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.spawning.local.LocalSpawnBeacon;

import org.hystuck.HyStuck;
import org.hystuck.components.PositionHistoryComponent;

import javax.annotation.Nonnull;

public class PositionInitSystem extends EntityTickingSystem<EntityStore> {

    private Query<EntityStore> query;

    @Nonnull
    public Query<EntityStore> getQuery() {
        if (query == null) {
            Query.and(TransformComponent.getComponentType());
            query = Query.not(PositionHistoryComponent.getComponentType());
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
        if (chunk.getComponent(index, PlayerRef.getComponentType()) != null) {
            return;
        }

        Ref<EntityStore> ref = chunk.getReferenceTo(index);
        cb.addComponent(
                ref,
                PositionHistoryComponent.getComponentType(),
                new PositionHistoryComponent(
                        HyStuck.get().getPositionSampleIntervalTicks(),
                        HyStuck.get().getMaxHistorySeconds()
                )
        );
    }
}
