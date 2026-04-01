package org.hystuck.systems.utils;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.components.*;
import org.hystuck.service.CloneService;

import javax.annotation.Nonnull;

/**
 * When {@link RewindTrackerComponent} reports all rewinds finished and the entity has {@link RewindPendingComponent}
 * but no active {@link RewindStateComponent}, spawns a paradox clone via {@link CloneService#spawnClone}.
 * <p>
 * Query: {@link RewindPendingComponent}, {@link RewindTrackerComponent}.
 */
public class RewindCompletionSystem extends EntityTickingSystem<EntityStore> {

    /** Creates the system; registered from {@link org.hystuck.HyStuck#setup()}. */
    public RewindCompletionSystem() {
    }

    private Query<EntityStore> query;

    /**
     * @return players (or entities) pending clone spawn with an active rewind tracker
     */
    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        if (query == null) {
            query = Query.and(
                    RewindPendingComponent.getComponentType(),
                    RewindTrackerComponent.getComponentType()
            );
        }
        return query;
    }

    /**
     * @return {@code false} (single-threaded)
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

        RewindTrackerComponent tracker = chunk.getComponent(
                index, RewindTrackerComponent.getComponentType());
        if (tracker == null || !tracker.allComplete()) return;
        if (!tracker.allComplete()) return;

        if (chunk.getComponent(index, RewindStateComponent.getComponentType()) != null) return;

        RewindPendingComponent pending =
                chunk.getComponent(index, RewindPendingComponent.getComponentType());
        if (pending == null) return;

        Ref<EntityStore> ref = chunk.getReferenceTo(index);
        World world = store.getExternalData().getWorld();

        CloneService.spawnClone(ref, cb, world, pending.getRewindSeconds());

        cb.removeComponent(ref, RewindPendingComponent.getComponentType());
    }
}