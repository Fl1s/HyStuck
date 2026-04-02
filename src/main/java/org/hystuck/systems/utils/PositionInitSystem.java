package org.hystuck.systems.utils;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.GameConstants;
import org.hystuck.HyStuck;
import org.hystuck.components.PositionHistoryComponent;

import javax.annotation.Nonnull;

/**
 * Adds {@link PositionHistoryComponent} to entities that have a transform but no history yet (typically one-shot
 * initialization for rewind-capable bodies).
 */
public class PositionInitSystem extends EntityTickingSystem<EntityStore> {

    private Query<EntityStore> query;

    /**
     * Creates the system; registered from {@link org.hystuck.HyStuck#setup()}.
     */
    public PositionInitSystem() {
    }

    /**
     * @return entities with a transform but no {@link PositionHistoryComponent} yet
     */
    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        if (query == null) {
            query = Query.and(
                    TransformComponent.getComponentType(),
                    Query.not(PositionHistoryComponent.getComponentType())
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
     * Attaches a new {@link PositionHistoryComponent} configured from {@link HyStuck}.
     *
     * @param dt    delta seconds
     * @param index entity index in the chunk
     * @param chunk archetype chunk
     * @param store entity store
     * @param cb    command buffer for component add
     */
    @Override
    public void tick(float dt, int index,
                     @Nonnull ArchetypeChunk<EntityStore> chunk,
                     @Nonnull Store<EntityStore> store,
                     @Nonnull CommandBuffer<EntityStore> cb) {

        Ref<EntityStore> ref = chunk.getReferenceTo(index);
        cb.addComponent(
                ref,
                PositionHistoryComponent.getComponentType(),
                new PositionHistoryComponent(
                        GameConstants.positionSampleIntervalTicks,
                        GameConstants.maxHistorySeconds
                )
        );
    }
}
