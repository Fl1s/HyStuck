package org.hystuck.systems.utils;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.components.RewindPendingComponent;
import org.hystuck.components.RewindStateComponent;
import org.hystuck.service.BlockRollbackService;
import org.hystuck.service.CloneService;
import org.hystuck.service.RewindTracker;

import javax.annotation.Nonnull;

/**
 * When {@link org.hystuck.service.RewindTracker#allComplete()} and the entity has {@link org.hystuck.components.RewindPendingComponent},
 * spawns the paradox clone via {@link org.hystuck.service.CloneService} and removes the pending marker.
 */
public class RewindCompletionSystem extends EntityTickingSystem<EntityStore> {

    /** Creates the system (registered by the plugin). */
    public RewindCompletionSystem() {
    }

    private Query<EntityStore> query;

    /**
     * @return entities that carry {@link RewindPendingComponent}
     */
    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        if (query == null) {
            query = Query.and(RewindPendingComponent.getComponentType());
        }
        return query;
    }

    /**
     * @return {@code false} (runs single-threaded)
     */
    @Override
    public boolean isParallel(int a, int b) {
        return false;
    }

    /**
     * Spawns a paradox clone when no rewinds are active and the entity has no {@link RewindStateComponent}.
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

        if (!RewindTracker.allComplete()) return;

        if (chunk.getComponent(index, RewindStateComponent.getComponentType()) != null) return;

        RewindPendingComponent pending =
                chunk.getComponent(index, RewindPendingComponent.getComponentType());
        if (pending == null) return;

        Ref<EntityStore> ref = chunk.getReferenceTo(index);
        World world = store.getExternalData().getWorld();

        CloneService.spawnClone(ref, cb, world, pending.getRewindSeconds());

        BlockRollbackService.applyRollbackForRewind(
                ref, store, world, pending.getRewindSeconds());

        cb.removeComponent(ref, RewindPendingComponent.getComponentType());
    }
}
