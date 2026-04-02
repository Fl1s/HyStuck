package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

/**
 * Attached alongside {@link RewindStateComponent} on players that have {@link BlockHistoryComponent}.
 * Drives gradual block rollback in sync with the entity rewind animation: blocks are undone in reverse
 * chronological order as rewind {@link RewindStateComponent#getProgress()} increases from 0 to 1.
 *
 * @see org.hystuck.systems.utils.RewindSystem
 */
public class BlockRewindStateComponent implements Component<EntityStore> {

    /**
     * Block deltas sorted newest-first; each entry is undone when rewind progress
     * passes the fraction corresponding to its original tick.
     */
    private final List<BlockHistoryComponent.BlockDelta> newestFirst;
    private final long originalTick;
    private final long rewindTicks;
    private int appliedCount = 0;

    /**
     * @param newestFirst  deltas newest-first, covering the rewind window
     * @param originalTick world tick when the rewind started
     * @param rewindTicks  total tick span of the rewind window
     */
    public BlockRewindStateComponent(@Nonnull List<BlockHistoryComponent.BlockDelta> newestFirst,
                                     long originalTick,
                                     long rewindTicks) {
        this.newestFirst = newestFirst;
        this.originalTick = originalTick;
        this.rewindTicks = rewindTicks;
    }

    /**
     * @return plugin-registered type for this component
     */
    @Nonnull
    public static ComponentType<EntityStore, BlockRewindStateComponent> getComponentType() {
        return HyStuck.get().getBlockRewindStateComponentType();
    }

    /**
     * Returns and advances past all deltas whose original tick is "in the future" relative
     * to the current rewind position.
     *
     * @param progress current rewind progress in {@code [0, 1]}
     * @return deltas to undo this tick; empty when none are due
     */
    @Nonnull
    public List<BlockHistoryComponent.BlockDelta> pollForProgress(float progress) {
        long targetTick = this.originalTick - (long) (progress * (float) this.rewindTicks);
        List<BlockHistoryComponent.BlockDelta> result = new ArrayList<>();

        while (this.appliedCount < this.newestFirst.size() && this.newestFirst.get(this.appliedCount).tick() > targetTick) {
            result.add(this.newestFirst.get(this.appliedCount++));
        }

        return result;
    }

    /**
     * @return {@code true} when all deltas have been applied
     */
    public boolean isFinished() {
        return appliedCount >= newestFirst.size();
    }

    @Nonnull
    @Override
    public Component<EntityStore> clone() {
        BlockRewindStateComponent copy = new BlockRewindStateComponent(
                new ArrayList<>(newestFirst), originalTick, rewindTicks);
        copy.appliedCount = this.appliedCount;
        return copy;
    }
}