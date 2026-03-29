package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.math.vector.Vector3i;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.GameConstants;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Ring buffer of block edits performed by this player for rewind rollback.
 * Entries are evicted by tick cutoff (aligned with pose history span) and a hard max count.
 */
public class BlockHistoryComponent implements Component<EntityStore> {

    /**
     * Hard cap on stored deltas to bound memory if the player spams placements.
     */
    public static final int MAX_ENTRIES = 8192;
    private boolean rollbackInProgress = false;

    private final Deque<BlockDelta> deltas;
    private final int maxHistorySeconds;

    public BlockHistoryComponent(int maxHistorySeconds) {
        this.deltas = new ArrayDeque<>(512);
        this.maxHistorySeconds = maxHistorySeconds;
    }

    @Nonnull
    public static ComponentType<EntityStore, BlockHistoryComponent> getComponentType() {
        return HyStuck.get().getBlockChangeHistoryComponentType();
    }

    /**
     * Records a block break: restores {@link #broken()} on undo.
     */
    public void recordBreak(long tick, @Nonnull Vector3i pos, @Nonnull BlockType broken) {
        trimOldByTick(tick);
        enqueue(new BlockDelta.BreakRecord(tick, pos.getX(), pos.getY(), pos.getZ(), broken));
    }

    /**
     * Records a block placement: restores {@link #pre()} on undo (world state before the place).
     */
    public void recordPlace(long tick,
                            @Nonnull Vector3i pos,
                            @Nonnull BlockType pre,
                            @Nullable RotationTuple preRotation,
                            @Nonnull RotationTuple placeRotation) {
        trimOldByTick(tick);
        enqueue(new BlockDelta.PlaceRecord(tick, pos.getX(), pos.getY(), pos.getZ(), pre, preRotation, placeRotation));
    }

    private void trimOldByTick(long currentTick) {
        long minTick = currentTick - GameConstants.secondsToTicks((float) maxHistorySeconds);
        while (!deltas.isEmpty() && deltas.peekFirst().tick() < minTick) {
            deltas.removeFirst();
        }
    }

    private void enqueue(@Nonnull BlockDelta delta) {
        while (deltas.size() >= MAX_ENTRIES) {
            deltas.removeFirst();
        }
        deltas.addLast(delta);
    }

    /**
     * @param currentTick world tick
     * @param rewindTicks how far back in ticks the rewind covers
     * @return deltas in this window, newest first (for reverse application)
     */
    @Nonnull
    public List<BlockDelta> collectWindowNewestFirst(long currentTick, long rewindTicks) {
        long cutoff = currentTick - rewindTicks;
        ArrayList<BlockDelta> list = new ArrayList<>();
        for (BlockDelta d : deltas) {
            if (d.tick() >= cutoff) {
                list.add(d);
            }
        }
        ArrayList<BlockDelta> newestFirst = new ArrayList<>(list.size());
        for (int i = list.size() - 1; i >= 0; i--) {
            newestFirst.add(list.get(i));
        }
        return newestFirst;
    }

    public void clear() {
        deltas.clear();
    }

    /**
     * Removes deltas in {@code [currentTick - rewindTicks, currentTick]} after they have been undone.
     */
    public void evictRewoundWindow(long currentTick, long rewindTicks) {
        long cutoff = currentTick - rewindTicks;
        deltas.removeIf(d -> d.tick() >= cutoff);
    }

    public void beginRollback() { this.rollbackInProgress = true; }
    public void endRollback() { this.rollbackInProgress = false; }
    public boolean isRollbackInProgress() { return rollbackInProgress; }

    @Nonnull
    @Override
    public Component<EntityStore> clone() {
        BlockHistoryComponent c = new BlockHistoryComponent(maxHistorySeconds);
        c.deltas.addAll(this.deltas);
        return c;
    }

    /**
     * Single reversible block edit attributed to this player.
     */
    public sealed interface BlockDelta permits BlockDelta.BreakRecord, BlockDelta.PlaceRecord {
        long tick();

        int x();

        int y();

        int z();

        /**
         * Undo: restore block that was removed.
         */
        record BreakRecord(long tick, int x, int y, int z, @Nonnull BlockType broken) implements BlockDelta {
        }

        /**
         * Undo: restore {@code pre} (and optional rotations) before the placement.
         */
        record PlaceRecord(long tick, int x, int y, int z,
                          @Nonnull BlockType pre,
                          @Nullable RotationTuple preRotation,
                          @Nonnull RotationTuple placeRotation) implements BlockDelta {
        }
    }
}
