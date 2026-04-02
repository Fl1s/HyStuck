package org.hystuck.systems.blocks;

import com.hypixel.hytale.component.*;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.components.BlockHistoryComponent;
import org.hystuck.components.BlockPlaybackComponent;

import javax.annotation.Nonnull;

/**
 * Drives {@link BlockPlaybackComponent}: applies due block deltas each tick in chronological order,
 * then removes the transient entity when all deltas have been played back.
 * <p>
 * Query: {@link BlockPlaybackComponent}.
 */
public class BlockPlaybackSystem extends EntityTickingSystem<EntityStore> {

    private Query<EntityStore> query;

    /**
     * Creates the system; registered from {@link org.hystuck.HyStuck#setup()}.
     */
    public BlockPlaybackSystem() {
    }

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        if (query == null) {
            query = Query.and(BlockPlaybackComponent.getComponentType());
        }
        return query;
    }

    @Override
    public boolean isParallel(int archetypeChunkSize, int taskCount) {
        return false;
    }

    /**
     * Applies all block deltas whose tick has been reached, then despawns the entity when finished.
     *
     * @param dt    delta seconds
     * @param index entity index within the chunk
     * @param chunk archetype chunk
     * @param store entity store
     * @param cb    command buffer
     */
    @Override
    public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> cb) {
        BlockPlaybackComponent playback = chunk.getComponent(index, BlockPlaybackComponent.getComponentType());
        if (playback != null) {
            Ref<EntityStore> ref = chunk.getReferenceTo(index);
            if (playback.isFinished()) {
                cb.removeEntity(ref, RemoveReason.REMOVE);
            } else {
                World world = store.getExternalData().getWorld();

                for (BlockHistoryComponent.BlockDelta delta : playback.poll(world.getTick())) {
                    switch (delta) {
                        case BlockHistoryComponent.BlockDelta.BreakRecord br ->
                                world.setBlock(br.x(), br.y(), br.z(), "Empty");
                        case BlockHistoryComponent.BlockDelta.PlaceRecord pr ->
                                world.setBlock(pr.x(), pr.y(), pr.z(), pr.placed().getId(), pr.placeRotation().index());
                    }
                }

            }
        }
    }
}