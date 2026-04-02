package org.hystuck.systems.utils;

import com.hypixel.hytale.component.*;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.server.core.entity.UUIDComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.modules.time.WorldTimeResource;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.GameConstants;
import org.hystuck.components.*;
import org.hystuck.service.BlockRollbackService;
import org.hystuck.service.CloneService;

import javax.annotation.Nonnull;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * When {@link RewindTrackerComponent} reports all rewinds finished and the entity has {@link RewindPendingComponent}
 * but no active {@link RewindStateComponent}, spawns a paradox clone via {@link CloneService#spawnClone}.
 * <p>
 * Query: {@link RewindPendingComponent}, {@link RewindTrackerComponent}.
 */
public class RewindCompletionSystem extends EntityTickingSystem<EntityStore> {

    private Query<EntityStore> query;

    /**
     * Creates the system; registered from {@link org.hystuck.HyStuck#setup()}.
     */
    public RewindCompletionSystem() {
    }

    /**
     * @return players (or entities) pending clone spawn with an active rewind tracker
     */
    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        if (query == null) {
            query = Query.and(RewindPendingComponent.getComponentType(), RewindTrackerComponent.getComponentType());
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
    public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> cb) {
        RewindTrackerComponent tracker = chunk.getComponent(index, RewindTrackerComponent.getComponentType());
        if (tracker != null && tracker.allComplete()) {
            if (tracker.allComplete()) {
                if (chunk.getComponent(index, RewindStateComponent.getComponentType()) == null) {
                    RewindPendingComponent pending = chunk.getComponent(index, RewindPendingComponent.getComponentType());
                    if (pending != null) {
                        Ref<EntityStore> ref = chunk.getReferenceTo(index);
                        World world = store.getExternalData().getWorld();
                        CloneService.spawnClone(ref, cb, world, pending.getRewindSeconds());
                        WorldTimeResource worldTime = store.getResource(WorldTimeResource.getResourceType());
                        if (!world.getWorldConfig().isGameTimePaused()) {
                            double secondsPerTick = WorldTimeResource.getSecondsPerTick(world);
                            long rewindTicks = GameConstants.secondsToTicks(pending.getRewindSeconds());
                            long nanosToSubtract = (long) ((double) rewindTicks * secondsPerTick * (double) 1.0E9F);
                            Instant targetTime = worldTime.getGameTime().minusNanos(nanosToSubtract);
                            if (targetTime.isBefore(WorldTimeResource.ZERO_YEAR)) {
                                targetTime = WorldTimeResource.ZERO_YEAR;
                            }

                            worldTime.setGameTime(targetTime, world, store);
                        }

                        BlockHistoryComponent blockHistory = store.getComponent(ref, BlockHistoryComponent.getComponentType());
                        if (blockHistory != null) {
                            long rewindTicks = GameConstants.secondsToTicks(pending.getRewindSeconds());
                            long currentTick = world.getTick();
                            List<BlockHistoryComponent.BlockDelta> newestFirst = blockHistory.collectWindowNewestFirst(currentTick, rewindTicks);
                            if (!newestFirst.isEmpty()) {
                                List<BlockHistoryComponent.BlockDelta> chronological = new ArrayList(newestFirst.size());

                                for (int i = newestFirst.size() - 1; i >= 0; --i) {
                                    chronological.add(newestFirst.get(i));
                                }

                                BlockRollbackService.applyRollbackForRewind(ref, store, world, pending.getRewindSeconds());
                                long spawnTick = world.getTick();
                                long baseTick = chronological.getFirst().tick();
                                Holder<EntityStore> holder = EntityStore.REGISTRY.newHolder();
                                holder.addComponent(BlockPlaybackComponent.getComponentType(), new BlockPlaybackComponent(chronological, spawnTick, baseTick));
                                holder.ensureComponent(UUIDComponent.getComponentType());
                                holder.addComponent(NetworkId.getComponentType(), new NetworkId(cb.getExternalData().takeNextNetworkId()));
                                cb.addEntity(holder, AddReason.SPAWN);
                            }
                        }

                        cb.removeComponent(ref, RewindPendingComponent.getComponentType());
                    }
                }
            }
        }
    }
}