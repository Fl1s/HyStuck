package org.hystuck.systems.clones;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.components.PositionHistoryComponent;
import org.hystuck.systems.buffers.SpatialTickBuffer;

import javax.annotation.Nonnull;

/**
 * Pushes clone entity positions into {@link SpatialTickBuffer} (clones channel).
 */
public class CloneCollectorSystem extends EntityTickingSystem<EntityStore> {

    private Query<EntityStore> query;

    /**
     * Creates the system; registered from {@link org.hystuck.HyStuck#setup()}.
     */
    public CloneCollectorSystem() {
    }

    /**
     * @return non-player entities with transform and position history (clone channel sources)
     */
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

    /**
     * @return {@code false} (single-threaded)
     */
    @Override
    public boolean isParallel(int archetypeChunkSize, int taskCount) {
        return false;
    }

    /**
     * Registers clone positions in {@link SpatialTickBuffer} (skips player-controlled entities).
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

        if (chunk.getComponent(index, PlayerRef.getComponentType()) != null) return;

        TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
        if (transform == null) return;

        long currentTick = store.getExternalData().getWorld().getTick();
        SpatialTickBuffer.resetIfNeeded(currentTick);

        SpatialTickBuffer.addClone(
                chunk.getReferenceTo(index),
                transform.getPosition().clone());
    }
}