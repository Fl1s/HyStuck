package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

/**
 * Attached to a transient world-entity that drives forward block playback after a rewind.
 * Contains an ordered (oldest-first) list of {@link BlockHistoryComponent.BlockDelta}s to apply
 * as wall-clock time elapses since spawn. Ticks are remapped relative to {@link #startTick}
 * so that playback proceeds at real-time speed regardless of the original recording timestamps.
 *
 * @see org.hystuck.systems.blocks.BlockPlaybackSystem
 */
public class BlockPlaybackComponent implements Component<EntityStore> {

    private final List<BlockHistoryComponent.BlockDelta> deltas;
    private final long startTick;
    private final long baseTick;
    private int currentIndex = 0;

    /**
     * @param deltas    block deltas in chronological order (oldest first)
     * @param startTick world tick when this component is created; used as playback origin
     * @param baseTick  tick of the oldest (first) delta; defines the playback start offset
     */
    public BlockPlaybackComponent(List<BlockHistoryComponent.BlockDelta> deltas, long startTick, long baseTick) {
        this.deltas = deltas;
        this.startTick = startTick;
        this.baseTick = baseTick;
    }

    /**
     * @return plugin-registered type for this component
     */
    @Nonnull
    public static ComponentType<EntityStore, BlockPlaybackComponent> getComponentType() {
        return HyStuck.get().getBlockPlaybackComponentType();
    }

    /**
     * Returns and advances past all deltas that are due given the current world tick.
     * Each delta's original tick is remapped: a delta recorded {@code N} ticks after
     * {@link #baseTick} becomes due {@code N} ticks after {@link #startTick}.
     *
     * @return deltas ready to be applied this tick; empty when none are due
     */

    public List<BlockHistoryComponent.BlockDelta> poll(long worldTick) {
        long elapsed = worldTick - this.startTick;
        long targetTick = this.baseTick + elapsed;
        List<BlockHistoryComponent.BlockDelta> result = new ArrayList<>();

        while (this.currentIndex < this.deltas.size() && this.deltas.get(this.currentIndex).tick() <= targetTick) {
            result.add(this.deltas.get(this.currentIndex++));
        }

        return result;
    }

    /**
     * @return {@code true} when all deltas have been applied
     */
    public boolean isFinished() {
        return currentIndex >= deltas.size();
    }

    @Nonnull
    @Override
    public Component<EntityStore> clone() {
        BlockPlaybackComponent copy = new BlockPlaybackComponent(
                new ArrayList<>(this.deltas), this.startTick, this.baseTick);
        copy.currentIndex = this.currentIndex;
        return copy;
    }
}