package org.hystuck.systems;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.components.ParadoxCloneComponent;
import org.hystuck.components.PositionHistoryComponent;
import org.hystuck.systems.buffers.MobBuffer;

import javax.annotation.Nonnull;

public class MobCollectorSystem extends EntityTickingSystem<EntityStore> {

    private Query<EntityStore> query;

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        if (query == null) {
            query = Query.and(
                    TransformComponent.getComponentType(),
                    PositionHistoryComponent.getComponentType()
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

        if (chunk.getComponent(index, PlayerRef.getComponentType()) != null) return;
        if (chunk.getComponent(index, ParadoxCloneComponent.getComponentType()) != null) return;

        TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
        if (transform == null) return;

        long currentTick = store.getExternalData().getWorld().getTick();
        MobBuffer.resetIfNeeded(currentTick);

        MobBuffer.add(
                chunk.getReferenceTo(index),
                transform.getPosition().clone());
    }
}
