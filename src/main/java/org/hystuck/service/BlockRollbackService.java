package org.hystuck.service;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.WorldChunk;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.GameConstants;
import org.hystuck.components.BlockHistoryComponent;
import org.hystuck.components.BlockHistoryComponent.BlockDelta;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * Applies reverse block deltas (rollback) for a rewind window using {@link World} block accessors.
 * Skips positions whose chunk is not loaded to avoid forcing chunk loads.
 */
public final class BlockRollbackService {

    private BlockRollbackService() {
    }

    /**
     * Undoes all {@link BlockDelta}s in the rewind span (newest first), then evicts the rewound window
     * from {@link BlockHistoryComponent} so the same edits are not undone again.
     * Wraps all world mutations in {@link BlockHistoryComponent#beginRollback()} /
     * {@link BlockHistoryComponent#endRollback()} to suppress re-recording.
     *
     * @param ref           player entity
     * @param store         entity store
     * @param world         world containing blocks
     * @param rewindSeconds logical rewind duration in seconds (before speed scaling)
     */
    public static void applyRollbackForRewind(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull World world, float rewindSeconds) {
        BlockHistoryComponent history = store.getComponent(ref, BlockHistoryComponent.getComponentType());
        if (history != null) {
            long currentTick = world.getTick();
            long rewindTicks = GameConstants.secondsToTicks(rewindSeconds);
            List<BlockHistoryComponent.BlockDelta> newestFirst = history.collectWindowNewestFirst(currentTick, rewindTicks);
            history.beginRollback();

            try {
                for (BlockHistoryComponent.BlockDelta delta : newestFirst) {
                    if (isChunkLoaded(world, delta.x(), delta.z())) {
                        switch (delta) {
                            case BlockHistoryComponent.BlockDelta.BreakRecord br:
                                String id = br.broken().getId();
                                if (id == null || id.isEmpty()) {
                                    id = "Empty";
                                }

                                world.setBlock(br.x(), br.y(), br.z(), id);
                                break;
                            case BlockHistoryComponent.BlockDelta.PlaceRecord pr:
                                String preId = pr.pre().getId();
                                if (preId == null || preId.isEmpty() || preId.equalsIgnoreCase("Air")) {
                                    preId = "Empty";
                                }

                                RotationTuple preRot = pr.preRotation();
                                if (preRot != null) {
                                    world.setBlock(pr.x(), pr.y(), pr.z(), preId, preRot.index());
                                } else {
                                    world.setBlock(pr.x(), pr.y(), pr.z(), preId);
                                }
                                break;
                        }
                    }
                }
            } finally {
                history.endRollback();
            }

        }
    }

    private static boolean isChunkLoaded(@Nonnull World world, int blockX, int blockZ) {
        long idx = ChunkUtil.indexChunkFromBlock(blockX, blockZ);
        WorldChunk c = world.getChunkIfLoaded(idx);
        return c != null;
    }
}