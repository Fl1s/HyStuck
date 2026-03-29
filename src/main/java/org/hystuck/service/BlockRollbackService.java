package org.hystuck.service;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.WorldChunk;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.GameConstants;
import org.hystuck.HyStuck;
import org.hystuck.components.BlockHistoryComponent;
import org.hystuck.components.BlockHistoryComponent.BlockDelta;
import org.hystuck.components.RewindStateComponent;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.logging.Level;

/**
 * Reverses recorded block placements and breaks for a rewind window using {@link World} block accessors.
 */
public final class BlockRollbackService {

    private BlockRollbackService() {
    }

    /**
     * Applies undo for all {@link BlockDelta}s in the rewind span, newest operations first.
     * Skips positions whose chunk is not loaded.
     *
     * @param ref           player entity
     * @param store         entity store
     * @param world         world containing blocks
     * @param rewindSeconds rewind duration (same as {@link RewindStateComponent} logical span before speed scaling)
     */
    public static void applyRollbackForRewind(@Nonnull Ref<EntityStore> ref,
                                              @Nonnull Store<EntityStore> store,
                                              @Nonnull World world,
                                              float rewindSeconds) {
        BlockHistoryComponent history = store.getComponent(ref, BlockHistoryComponent.getComponentType());
        if (history == null) {
            return;
        }

        long currentTick = world.getTick();
        long rewindTicks = GameConstants.secondsToTicks(rewindSeconds);

        HyStuck.get().getLogger().at(Level.INFO).log(
                "[BlockRollback] ref=%s, rewindSeconds=%.1f, history=%s",
                ref, rewindSeconds,
                history != null ? "size=" + history.collectWindowNewestFirst(currentTick, rewindTicks).size() : "NULL");

        List<BlockDelta> newestFirst = history.collectWindowNewestFirst(currentTick, rewindTicks);
        history.beginRollback();
        try {
            for (BlockDelta delta : newestFirst) {
                if (!isChunkLoaded(world, delta.x(), delta.z())) {
                    continue;
                }
                switch (delta) {
                    case BlockDelta.BreakRecord br -> {
                        System.out.println("[BlockRollback] Restoring break at " + br.x() + "," + br.y() + "," + br.z() + " → " + br.broken().getId());
                        world.setBlock(br.x(), br.y(), br.z(), br.broken().getId());
                    }
                    case BlockDelta.PlaceRecord pr -> {
                        BlockType pre = pr.pre();
                        String blockId = pre.getId();

                        System.out.println("[BlockRollback] Restoring place at "
                                + pr.x() + "," + pr.y() + "," + pr.z()
                                + " → '" + blockId + "'");

                        if ("Empty".equals(blockId) || blockId == null || blockId.isEmpty()) {
                            blockId = "Editor_Empty";
                        }

                        RotationTuple preRot = pr.preRotation();
                        if (preRot != null) {
                            world.setBlock(pr.x(), pr.y(), pr.z(), blockId, preRot.index());
                        } else {
                            world.setBlock(pr.x(), pr.y(), pr.z(), blockId);
                        }
                    }
                }
            }
        } finally {
            history.endRollback();
        }
        history.evictRewoundWindow(currentTick, rewindTicks);
    }

    private static boolean isChunkLoaded(@Nonnull World world, int blockX, int blockZ) {
        long idx = ChunkUtil.indexChunkFromBlock(blockX, blockZ);
        WorldChunk c = world.getChunkIfLoaded(idx);
        return c != null;
    }
}
