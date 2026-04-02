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
 * Ring buffer of block edits performed by this player, retained for rewind rollback and clone playback.
 * Entries are evicted by tick cutoff (aligned with position history span) and a hard cap.
 */
public class BlockHistoryComponent implements Component<EntityStore> {

    /**
     * Hard cap on stored deltas to bound memory when the player spams placements.
     */
    public static final int MAX_ENTRIES = 8192;
    private final Deque<BlockDelta> deltas = new ArrayDeque<>(512);
    private final int maxHistorySeconds;
    private boolean rollbackInProgress = false;

    /**
     * @param maxHistorySeconds upper bound on retained history; entries older than this window are dropped
     */
    public BlockHistoryComponent(int maxHistorySeconds) {
        this.maxHistorySeconds = maxHistorySeconds;
    }

    /**
     * @return plugin-registered type for this component
     */
    @Nonnull
    public static ComponentType<EntityStore, BlockHistoryComponent> getComponentType() {
        return HyStuck.get().getBlockHistoryComponentType();
    }

    /**
     * Records a block break; the broken block is restored when this delta is applied in reverse.
     *
     * @param tick   world tick when the break occurred
     * @param pos    block position
     * @param broken block type that was removed
     */
    public void recordBreak(long tick, @Nonnull Vector3i pos,
                            @Nonnull BlockType pre, @Nullable RotationTuple preRotation,
                            @Nonnull BlockType broken) {
        trimOldByTick(tick);
        enqueue(new BlockDelta.BreakRecord(tick, pos.getX(), pos.getY(), pos.getZ(),
                pre, preRotation, broken));
    }

    /**
     * Records a block placement; the previous block state is restored when this delta is applied in reverse,
     * and {@code placed} is re-applied during clone forward playback.
     *
     * @param tick          world tick when the placement occurred
     * @param pos           block position
     * @param pre           block type occupying the position before the placement
     * @param preRotation   rotation of the pre-existing block, or {@code null} if none
     * @param placed        block type that was placed
     * @param placeRotation rotation applied to the placed block
     */
    public void recordPlace(long tick,
                            @Nonnull Vector3i pos,
                            @Nonnull BlockType pre,
                            @Nullable RotationTuple preRotation,
                            @Nonnull BlockType placed,
                            @Nonnull RotationTuple placeRotation) {
        trimOldByTick(tick);
        enqueue(new BlockDelta.PlaceRecord(tick, pos.getX(), pos.getY(), pos.getZ(),
                pre, preRotation, placed, placeRotation));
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
     * Collects all deltas in the window {@code [currentTick - rewindTicks, currentTick]}, newest first.
     *
     * @param currentTick world tick at query time
     * @param rewindTicks how many ticks back the window extends
     * @return list of deltas in newest-first order (ready for reverse application)
     */
    @Nonnull
    public List<BlockDelta> collectWindowNewestFirst(long currentTick, long rewindTicks) {
        long cutoff = currentTick - rewindTicks;
        List<BlockDelta> list = new ArrayList<>();
        for (BlockDelta d : this.deltas) {
            if (d.tick() >= cutoff) {
                list.add(d);
            }
        }
        List<BlockDelta> newestFirst = new ArrayList<>(list.size());
        for (int i = list.size() - 1; i >= 0; --i) {
            newestFirst.add(list.get(i));
        }
        return newestFirst;
    }

    /**
     * Removes all deltas in {@code [currentTick - rewindTicks, currentTick]} after they have been undone.
     *
     * @param currentTick world tick at eviction time
     * @param rewindTicks span in ticks of the rewound window
     */
    public void evictRewoundWindow(long currentTick, long rewindTicks) {
        long cutoff = currentTick - rewindTicks;
        deltas.removeIf(d -> d.tick() >= cutoff);
    }

    /**
     * Suppresses recording while a programmatic rollback is in progress to avoid feedback loops.
     */
    public void beginRollback() {
        this.rollbackInProgress = true;
    }

    /**
     * Re-enables recording after a programmatic rollback completes.
     */
    public void endRollback() {
        this.rollbackInProgress = false;
    }

    /**
     * @return {@code true} while a rollback is in progress; used by event systems to skip recording
     */
    public boolean isRollbackInProgress() {
        return rollbackInProgress;
    }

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
         * Undo: restore the block that was removed.
         *
         * @param broken block type to restore on rollback
         */
        record BreakRecord(long tick, int x, int y, int z,
                           @Nonnull BlockType pre,
                           @Nullable RotationTuple preRotation,
                           @Nonnull BlockType broken) implements BlockDelta {
        }

        /**
         * Undo: restore {@code pre}; forward replay: place {@code placed}.
         *
         * @param pre           block type before the placement (restored on rollback)
         * @param preRotation   pre-placement rotation, or {@code null}
         * @param placed        block type that was placed (re-applied during forward clone playback)
         * @param placeRotation rotation applied when placing
         */
        record PlaceRecord(long tick, int x, int y, int z,
                           @Nonnull BlockType pre,
                           @Nullable RotationTuple preRotation,
                           @Nonnull BlockType placed,
                           @Nonnull RotationTuple placeRotation) implements BlockDelta {
        }
    }
}